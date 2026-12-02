package com.cryptoswap.custody.application.controller.address;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.cryptoswap.custody.api.model.AddressRefusalReason;
import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.ApiError;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.InvalidValidateAddressRequestProvider;
import com.cryptoswap.custody.api.model.ValidateAddressRequest;
import com.cryptoswap.custody.test.RestControllerAbstractTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class InternalAddressControllerIntegrationTest extends RestControllerAbstractTest {

  private final BitGoStubs bitGo;

  @Autowired
  InternalAddressControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper, mockMvc);
    this.bitGo = new BitGoStubs(objectMapper, WireMockHolder.server());
  }

  @Test
  void shouldAcceptAnAddressTheVendorAccepts() throws Exception {
    // given
    bitGo.stubVerifyAddress(ETH_COIN, SOME_ETH_ADDRESS, true);
    var expected = new AddressValidationResponse(AssetCode.USDC_ERC20, SOME_ETH_ADDRESS, true, null, null);

    // when
    var result = validate(json(new ValidateAddressRequest(AssetCode.USDC_ERC20, SOME_ETH_ADDRESS)));

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(read(result, AddressValidationResponse.class)).isEqualTo(expected);
  }

  @Test
  void shouldRefuseAnAddressOfAnotherNetworkWithoutAskingTheVendor() throws Exception {
    // given
    var expected = new AddressValidationResponse(AssetCode.ETH, SOME_BTC_LEGACY_ADDRESS, false,
      AddressRefusalReason.WRONG_FORMAT,
      "This address does not have the Ethereum format: 0x followed by 40 hexadecimal characters.");

    // when
    var result = validate(json(new ValidateAddressRequest(AssetCode.ETH, SOME_BTC_LEGACY_ADDRESS)));

    // then
    assertThat(read(result, AddressValidationResponse.class)).isEqualTo(expected);
    assertThat(bitGo.verifyAddressRequests(ETH_COIN)).isZero();
  }

  @Test
  void shouldRefuseAnAddressTheVendorRejects() throws Exception {
    // given
    bitGo.stubVerifyAddress(BTC_COIN, SOME_BTC_BECH32_ADDRESS, false);
    var expected = new AddressValidationResponse(AssetCode.BTC, SOME_BTC_BECH32_ADDRESS, false,
      AddressRefusalReason.NOT_VALID_ON_NETWORK,
      "This address is not a valid Bitcoin address. Check it for a mistyped or missing character.");

    // when
    var result = validate(json(new ValidateAddressRequest(AssetCode.BTC, SOME_BTC_BECH32_ADDRESS)));

    // then
    assertThat(read(result, AddressValidationResponse.class)).isEqualTo(expected);
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidValidateAddressRequestProvider.class)
  void shouldRefuseAnInvalidRequestNamingTheField(ValidateAddressRequest request, String field, String message)
    throws Exception {
    // given
    var expected = new ApiError("CSW-CUS-0001", "Bad Request", "The request is not valid",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0001", Map.of(field, List.of(message))));

    // when
    var result = validate(json(request));

    // then
    assertApiError(result, 400, expected);
  }

  @Test
  void shouldRefuseAnUnsupportedAsset() throws Exception {
    // given
    var expected = new ApiError("CSW-CUS-0001", "Bad Request", "The request is not valid",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0001", Map.of("asset", List.of("is not a supported value: DOGE"))));

    // when
    var result = validate("{\"asset\": \"DOGE\", \"address\": \"D8vFz4p1L37jdg47HXKtSHA5uYLYxbGgPD\"}");

    // then
    assertApiError(result, 400, expected);
  }

  @Test
  void shouldRefuseABodyThatIsNotJson() throws Exception {
    // given
    var expected = new ApiError("CSW-CUS-0001", "Bad Request",
      "The request body could not be read; check that every Asset is one of BTC, ETH, USDT_ERC20, USDC_ERC20",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0001", Map.of()));

    // when
    var result = validate("{\"asset\": ");

    // then
    assertApiError(result, 400, expected);
  }

  // ADR-0019: an unavailable vendor answers 503 with our own code and no vendor text.
  @Test
  void shouldAnswerAnUnavailableVendorWithServiceUnavailable() throws Exception {
    // given
    bitGo.stubVerifyAddress(BTC_COIN, SOME_BTC_LEGACY_ADDRESS, HttpStatus.BAD_GATEWAY);
    var expected = new ApiError("CSW-CUS-0006", "Service Unavailable",
      "A service custody-service depends on is unavailable; try again later",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0006", Map.of()));

    // when
    var result = validate(json(new ValidateAddressRequest(AssetCode.BTC, SOME_BTC_LEGACY_ADDRESS)));

    // then
    assertApiError(result, 503, expected);
  }

  // ADR-0019: a check answered without isValid, or with a body that cannot be read, is unavailable.
  @ParameterizedTest
  @ValueSource(strings = {"{}", "not json"})
  void shouldAnswerABrokenVendorAnswerWithServiceUnavailable(String answer) throws Exception {
    // given
    bitGo.stubVerifyAddressAnswering(BTC_COIN, SOME_BTC_LEGACY_ADDRESS, HttpStatus.OK, answer);
    var expected = new ApiError("CSW-CUS-0006", "Service Unavailable",
      "A service custody-service depends on is unavailable; try again later",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0006", Map.of()));

    // when
    var result = validate(json(new ValidateAddressRequest(AssetCode.BTC, SOME_BTC_LEGACY_ADDRESS)));

    // then
    assertApiError(result, 503, expected);
  }

  // ADR-0019: a vendor 4xx refuses our own configuration, so it is a sanitised 500, never a 400.
  @Test
  void shouldAnswerAVendorRefusalWithoutItsDetail() throws Exception {
    // given
    bitGo.stubVerifyAddress(BTC_COIN, SOME_BTC_LEGACY_ADDRESS, HttpStatus.UNAUTHORIZED);
    var expected = new ApiError("CSW-CUS-0004", "Internal Server Error", "Internal Server Error",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0004", Map.of()));

    // when
    var result = validate(json(new ValidateAddressRequest(AssetCode.BTC, SOME_BTC_LEGACY_ADDRESS)));

    // then
    assertApiError(result, 500, expected);
  }

  private MvcResult validate(String body) throws Exception {
    return mockMvc.perform(post("/internal/v1/address-validations")
      .contentType(MediaType.APPLICATION_JSON)
      .content(body)).andReturn();
  }
}
