package com.cryptoswap.custody.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.jsonResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.api.model.AddressRefusalReason;
import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.CustodyApiFixtures;
import com.cryptoswap.custody.api.model.DepositAddressPoolResponse;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.github.tomakehurst.wiremock.WireMockServer;
import feign.FeignException;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

// The client as a consumer gets it: auto-configured from the base URL alone.
@SpringBootTest(webEnvironment = WebEnvironment.NONE)
class CustodyServiceClientIntegrationTest {

  private static final WireMockServer CUSTODY_SERVICE = start();
  private static final UUID EXCHANGE_ID = CustodyApiFixtures.SOME_EXCHANGE_ID;
  private static final String ETH_ADDRESS = CustodyApiFixtures.SOME_ETH_ADDRESS;

  private final CustodyServiceClient client;

  @SpringBootConfiguration
  @EnableAutoConfiguration
  static class Consumer {
  }

  @Autowired
  CustodyServiceClientIntegrationTest(CustodyServiceClient client) {
    this.client = client;
  }

  @DynamicPropertySource
  static void custodyServiceUrl(DynamicPropertyRegistry registry) {
    registry.add("application.clients.custody-service.url", CUSTODY_SERVICE::baseUrl);
  }

  @BeforeEach
  void resetStubs() {
    CUSTODY_SERVICE.resetAll();
  }

  @Test
  void shouldAssignADepositAddressWithoutAnAuthorizationHeader() {
    // given
    var path = "/internal/v1/exchanges/%s/deposit-address".formatted(EXCHANGE_ID);
    CUSTODY_SERVICE.stubFor(put(urlEqualTo(path))
      .withHeader("Authorization", absent())
      .withRequestBody(equalToJson("{\"asset\": \"ETH\"}"))
      .willReturn(okJson("{\"exchangeId\": \"%s\", \"asset\": \"ETH\", \"address\": \"%s\"}"
        .formatted(EXCHANGE_ID, ETH_ADDRESS))));

    // when
    var response = client.assignDepositAddress(EXCHANGE_ID, CustodyApiFixtures.ASSIGN_ETH_REQUEST);

    // then
    assertThat(response).isEqualTo(CustodyApiFixtures.SOME_ETH_DEPOSIT_ADDRESS);
    CUSTODY_SERVICE.verify(1, putRequestedFor(urlEqualTo(path)).withHeader("Authorization", absent()));
  }

  @Test
  void shouldReadAPool() {
    // given
    var path = "/internal/v1/deposit-address-pools/USDT_ERC20";
    CUSTODY_SERVICE.stubFor(get(urlEqualTo(path))
      .willReturn(okJson("{\"asset\": \"USDT_ERC20\", \"capacity\": 3, \"remaining\": 2}")));

    // when
    var response = client.depositAddressPool(AssetCode.USDT_ERC20);

    // then
    assertThat(response).isEqualTo(new DepositAddressPoolResponse(AssetCode.USDT_ERC20, 3, 2));
    CUSTODY_SERVICE.verify(1, getRequestedFor(urlEqualTo(path)).withHeader("Authorization", absent()));
  }

  @Test
  void shouldEstimateANetworkFee() {
    // given
    var path = "/internal/v1/network-fees/USDC_ERC20";
    CUSTODY_SERVICE.stubFor(get(urlEqualTo(path))
      .willReturn(okJson("{\"asset\": \"USDC_ERC20\", \"feeAsset\": \"ETH\", \"fee\": 0.0015}")));

    // when
    var response = client.estimateNetworkFee(AssetCode.USDC_ERC20);

    // then
    assertThat(response).isEqualTo(new NetworkFeeResponse(AssetCode.USDC_ERC20, AssetCode.ETH,
      new BigDecimal("0.0015")));
    CUSTODY_SERVICE.verify(1, getRequestedFor(urlEqualTo(path)).withHeader("Authorization", absent()));
  }

  @Test
  void shouldValidateAnAddress() {
    // given
    var path = "/internal/v1/address-validations";
    CUSTODY_SERVICE.stubFor(post(urlEqualTo(path))
      .withRequestBody(equalToJson("{\"asset\": \"BTC\", \"address\": \"%s\"}".formatted(ETH_ADDRESS)))
      .willReturn(okJson("""
        {"asset": "BTC", "address": "%s", "valid": false, "reason": "WRONG_FORMAT", "message": "Not Bitcoin."}
        """.formatted(ETH_ADDRESS))));
    var expected = new AddressValidationResponse(AssetCode.BTC, ETH_ADDRESS, false,
      AddressRefusalReason.WRONG_FORMAT, "Not Bitcoin.");

    // when
    var response = client.validateAddress(CustodyApiFixtures.VALIDATE_ETH_ADDRESS_FOR_BTC);

    // then
    assertThat(response).isEqualTo(expected);
    CUSTODY_SERVICE.verify(1, postRequestedFor(urlEqualTo(path)).withHeader("Authorization", absent()));
  }

  @Test
  void shouldSurfaceARefusalWithItsStatus() {
    // given
    CUSTODY_SERVICE.stubFor(put(urlEqualTo("/internal/v1/exchanges/%s/deposit-address".formatted(EXCHANGE_ID)))
      .willReturn(jsonResponse("{\"code\": \"CSW-CUS-0003\"}", 422)));

    // when / then
    assertThatThrownBy(() -> client.assignDepositAddress(EXCHANGE_ID, new AssignDepositAddressRequest(AssetCode.BTC)))
      .isInstanceOf(FeignException.UnprocessableEntity.class)
      .satisfies(e -> assertThat(((FeignException) e).contentUTF8()).contains("CSW-CUS-0003"));
  }

  // #46: an empty pool is the one assignment refusal a caller tells its Guest about.
  @Test
  void shouldTurnAnEmptyPoolIntoItsOwnException() {
    // given
    var body = """
      {"code": "CSW-CUS-0002", "status": "Conflict", "message": "No free Deposit Address for BTC"}
      """;
    CUSTODY_SERVICE.stubFor(put(urlEqualTo("/internal/v1/exchanges/%s/deposit-address".formatted(EXCHANGE_ID)))
      .willReturn(jsonResponse(body, 409)));

    // when / then
    assertThatThrownBy(() -> client.assignDepositAddress(EXCHANGE_ID, new AssignDepositAddressRequest(AssetCode.BTC)))
      .isInstanceOf(DepositAddressPoolEmptyException.class)
      .hasCauseInstanceOf(FeignException.Conflict.class);
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"code\": \"CSW-CUS-0009\"}", "", "not json"})
  void shouldSurfaceAnotherConflictAsAFeignException(String body) {
    // given
    CUSTODY_SERVICE.stubFor(put(urlEqualTo("/internal/v1/exchanges/%s/deposit-address".formatted(EXCHANGE_ID)))
      .willReturn(aResponse().withStatus(409).withBody(body)));

    // when / then
    assertThatThrownBy(() -> client.assignDepositAddress(EXCHANGE_ID, new AssignDepositAddressRequest(AssetCode.BTC)))
      .isInstanceOf(FeignException.Conflict.class);
  }

  @Test
  void shouldKeepThePoolEmptyCodeAsItsOwnConstant() {
    // when / then
    assertThat(CustodyServiceErrorCodes.DEPOSIT_ADDRESS_POOL_EMPTY).isEqualTo("CSW-CUS-0002");
  }

  // ADR-0019: an unavailable custody vendor surfaces as its own exception, which callers may retry.
  @Test
  void shouldTurnAnUnavailableVendorIntoItsOwnException() {
    // given
    var body = """
      {"code": "CSW-CUS-0006", "status": "Service Unavailable", "message": "try again later"}
      """;
    CUSTODY_SERVICE.stubFor(put(urlEqualTo("/internal/v1/exchanges/%s/deposit-address".formatted(EXCHANGE_ID)))
      .willReturn(jsonResponse(body, 503)));
    CUSTODY_SERVICE.stubFor(get(urlEqualTo("/internal/v1/deposit-address-pools/BTC"))
      .willReturn(jsonResponse(body, 503)));
    CUSTODY_SERVICE.stubFor(post(urlEqualTo("/internal/v1/address-validations")).willReturn(jsonResponse(body, 503)));

    // when / then
    assertThatThrownBy(() -> client.assignDepositAddress(EXCHANGE_ID, new AssignDepositAddressRequest(AssetCode.BTC)))
      .isInstanceOf(CustodyServiceUnavailableException.class)
      .hasCauseInstanceOf(FeignException.ServiceUnavailable.class)
      .hasMessage("custody-service answered CSW-CUS-0006: its custody vendor is unavailable");
    assertThatThrownBy(() -> client.depositAddressPool(AssetCode.BTC))
      .isInstanceOf(CustodyServiceUnavailableException.class);
    assertThatThrownBy(() -> client.validateAddress(CustodyApiFixtures.VALIDATE_ETH_ADDRESS_FOR_BTC))
      .isInstanceOf(CustodyServiceUnavailableException.class);
  }

  @Test
  void shouldKeepTheUnavailableCodeAsItsOwnConstant() {
    // when / then
    assertThat(CustodyServiceErrorCodes.CUSTODY_VENDOR_UNAVAILABLE).isEqualTo("CSW-CUS-0006");
  }

  @Test
  void shouldSurfaceAnotherServiceUnavailableAsAFeignException() {
    // given
    CUSTODY_SERVICE.stubFor(get(urlEqualTo("/internal/v1/deposit-address-pools/BTC"))
      .willReturn(jsonResponse("{\"code\": \"CSW-CUS-0004\"}", 503)));

    // when / then
    assertThatThrownBy(() -> client.depositAddressPool(AssetCode.BTC))
      .isInstanceOf(FeignException.ServiceUnavailable.class);
  }

  private static WireMockServer start() {
    var server = new WireMockServer(wireMockConfig().dynamicPort());
    server.start();
    return server;
  }
}
