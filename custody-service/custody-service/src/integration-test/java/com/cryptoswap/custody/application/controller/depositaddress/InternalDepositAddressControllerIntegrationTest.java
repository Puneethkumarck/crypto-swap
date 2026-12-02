package com.cryptoswap.custody.application.controller.depositaddress;

import static com.cryptoswap.custody.test.fixtures.AddressFixtures.OTHER_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_BECH32_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_BTC_LEGACY_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.AddressFixtures.SOME_ETH_ADDRESS;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.OTHER_EXCHANGE_ID;
import static com.cryptoswap.custody.test.fixtures.DepositAddressFixtures.SOME_EXCHANGE_ID;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_ADDRESS_CALL;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_ADDRESS_CALL;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.cryptoswap.custody.api.model.ApiError;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.AssignDepositAddressRequest;
import com.cryptoswap.custody.api.model.DepositAddressPoolResponse;
import com.cryptoswap.custody.api.model.DepositAddressResponse;
import com.cryptoswap.custody.api.model.InvalidAssignDepositAddressRequestProvider;
import com.cryptoswap.custody.test.RestControllerAbstractTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import tools.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ArgumentsSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class InternalDepositAddressControllerIntegrationTest extends RestControllerAbstractTest {

  private final JdbcTemplate jdbcTemplate;
  private final BitGoStubs bitGo;

  @Autowired
  InternalDepositAddressControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc,
    JdbcTemplate jdbcTemplate) {
    super(objectMapper, mockMvc);
    this.jdbcTemplate = jdbcTemplate;
    this.bitGo = new BitGoStubs(objectMapper, WireMockHolder.server());
  }

  @BeforeEach
  void emptyThePools() {
    jdbcTemplate.update("DELETE FROM deposit_address");
  }

  @Test
  void shouldAssignANewAddressFromTheVendor() throws Exception {
    // given
    bitGo.stubCreateAddress(ETH_ADDRESS_CALL, SOME_ETH_ADDRESS);
    var expected = new DepositAddressResponse(SOME_EXCHANGE_ID, AssetCode.ETH, SOME_ETH_ADDRESS);

    // when
    var result = assign(SOME_EXCHANGE_ID, AssetCode.ETH);

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(read(result, DepositAddressResponse.class)).isEqualTo(expected);
  }

  @Test
  void shouldReturnTheSameAddressForTheSameExchangeId() throws Exception {
    // given
    bitGo.stubCreateAddresses(ETH_ADDRESS_CALL, List.of(SOME_ETH_ADDRESS, OTHER_ETH_ADDRESS));
    var expected = new DepositAddressResponse(SOME_EXCHANGE_ID, AssetCode.ETH, SOME_ETH_ADDRESS);

    // when
    var first = read(assign(SOME_EXCHANGE_ID, AssetCode.ETH), DepositAddressResponse.class);
    var second = read(assign(SOME_EXCHANGE_ID, AssetCode.ETH), DepositAddressResponse.class);

    // then
    assertThat(List.of(first, second)).containsExactly(expected, expected);
    assertThat(bitGo.createAddressRequests(ETH_ADDRESS_CALL)).isEqualTo(1);
    assertThat(pool(AssetCode.ETH)).isEqualTo(new DepositAddressPoolResponse(AssetCode.ETH, 3, 2));
  }

  @Test
  void shouldRefuseTheSameExchangeIdForAnotherAsset() throws Exception {
    // given
    bitGo.stubCreateAddress(ETH_ADDRESS_CALL, SOME_ETH_ADDRESS);
    assign(SOME_EXCHANGE_ID, AssetCode.ETH);
    var expected = new ApiError("CSW-CUS-0003", "Unprocessable Content",
      "Exchange %s already holds a Deposit Address for ETH; it cannot be given one for BTC".formatted(SOME_EXCHANGE_ID),
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0003", Map.of()));

    // when
    var result = assign(SOME_EXCHANGE_ID, AssetCode.BTC);

    // then
    assertApiError(result, 422, expected);
    assertThat(bitGo.createAddressRequests(BTC_ADDRESS_CALL)).isZero();
  }

  @Test
  void shouldRefuseCleanlyWhenThePoolIsEmpty() throws Exception {
    // given
    bitGo.stubCreateAddresses(BTC_ADDRESS_CALL, List.of(SOME_BTC_LEGACY_ADDRESS, SOME_BTC_BECH32_ADDRESS));
    assign(SOME_EXCHANGE_ID, AssetCode.BTC);
    assign(OTHER_EXCHANGE_ID, AssetCode.BTC);
    var expected = new ApiError("CSW-CUS-0002", "Conflict", "The BTC Deposit Address pool is empty",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0002", Map.of()));

    // when
    var result = assign(UUID.randomUUID(), AssetCode.BTC);

    // then
    assertApiError(result, 409, expected);
    assertThat(bitGo.createAddressRequests(BTC_ADDRESS_CALL)).isEqualTo(2);
    assertThat(pool(AssetCode.BTC)).isEqualTo(new DepositAddressPoolResponse(AssetCode.BTC, 2, 0));
  }

  @Test
  void shouldReportTheRemainingSizeOfAPool() throws Exception {
    // given
    bitGo.stubCreateAddress(ETH_ADDRESS_CALL, SOME_ETH_ADDRESS);
    var before = pool(AssetCode.USDT_ERC20);

    // when
    assign(SOME_EXCHANGE_ID, AssetCode.USDT_ERC20);

    // then
    assertThat(List.of(before, pool(AssetCode.USDT_ERC20))).containsExactly(
      new DepositAddressPoolResponse(AssetCode.USDT_ERC20, 3, 3),
      new DepositAddressPoolResponse(AssetCode.USDT_ERC20, 3, 2));
  }

  @Test
  void shouldRefuseAPoolOfAnUnsupportedAsset() throws Exception {
    // given
    var expected = new ApiError("CSW-CUS-0001", "Bad Request", "The request is not valid",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0001", Map.of("asset", List.of("is not a supported value: DOGE"))));

    // when
    var result = mockMvc.perform(get("/internal/v1/deposit-address-pools/DOGE")).andReturn();

    // then
    assertApiError(result, 400, expected);
  }

  @ParameterizedTest
  @ArgumentsSource(InvalidAssignDepositAddressRequestProvider.class)
  void shouldRefuseAnInvalidAssignmentNamingTheField(AssignDepositAddressRequest request, String field,
    String message) throws Exception {
    // given
    var expected = new ApiError("CSW-CUS-0001", "Bad Request", "The request is not valid",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0001", Map.of(field, List.of(message))));

    // when
    var result = mockMvc.perform(put("/internal/v1/exchanges/{exchangeId}/deposit-address", SOME_EXCHANGE_ID)
      .contentType(MediaType.APPLICATION_JSON)
      .content(json(request))).andReturn();

    // then
    assertApiError(result, 400, expected);
  }

  @Test
  void shouldRefuseAnAssignmentOfAnUnsupportedAsset() throws Exception {
    // given
    var expected = new ApiError("CSW-CUS-0001", "Bad Request", "The request is not valid",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0001", Map.of("asset", List.of("is not a supported value: DOGE"))));

    // when
    var result = mockMvc.perform(put("/internal/v1/exchanges/{exchangeId}/deposit-address", SOME_EXCHANGE_ID)
      .contentType(MediaType.APPLICATION_JSON)
      .content("{\"asset\": \"DOGE\"}")).andReturn();

    // then
    assertApiError(result, 400, expected);
  }

  // ADR-0019: an unavailable vendor answers 503 with our own code; the reserved slot is released.
  @Test
  void shouldAnswerAnUnavailableVendorWithServiceUnavailable() throws Exception {
    // given
    bitGo.stubCreateAddress(BTC_ADDRESS_CALL, HttpStatus.SERVICE_UNAVAILABLE);
    var expected = new ApiError("CSW-CUS-0006", "Service Unavailable",
      "A service custody-service depends on is unavailable; try again later",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0006", Map.of()));

    // when
    var result = assign(SOME_EXCHANGE_ID, AssetCode.BTC);

    // then
    assertApiError(result, 503, expected);
    assertThat(pool(AssetCode.BTC)).isEqualTo(new DepositAddressPoolResponse(AssetCode.BTC, 2, 2));
  }

  // ADR-0019: an address answered without the address, or with a body that cannot be read, is unavailable; the
  // reserved slot is released.
  @ParameterizedTest
  @ValueSource(strings = {"{}", "not json"})
  void shouldAnswerABrokenVendorAnswerWithServiceUnavailable(String answer) throws Exception {
    // given
    bitGo.stubCreateAddressAnswering(BTC_ADDRESS_CALL, HttpStatus.OK, answer);
    var expected = new ApiError("CSW-CUS-0006", "Service Unavailable",
      "A service custody-service depends on is unavailable; try again later",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0006", Map.of()));

    // when
    var result = assign(SOME_EXCHANGE_ID, AssetCode.BTC);

    // then
    assertApiError(result, 503, expected);
    assertThat(pool(AssetCode.BTC)).isEqualTo(new DepositAddressPoolResponse(AssetCode.BTC, 2, 2));
  }

  // ADR-0019: a vendor 4xx refuses our own configuration, so it is a sanitised 500, never a 400.
  @Test
  void shouldAnswerAVendorRefusalWithoutItsDetail() throws Exception {
    // given
    bitGo.stubCreateAddress(BTC_ADDRESS_CALL, HttpStatus.FORBIDDEN);
    var expected = new ApiError("CSW-CUS-0004", "Internal Server Error", "Internal Server Error",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0004", Map.of()));

    // when
    var result = assign(SOME_EXCHANGE_ID, AssetCode.BTC);

    // then
    assertApiError(result, 500, expected);
    assertThat(pool(AssetCode.BTC)).isEqualTo(new DepositAddressPoolResponse(AssetCode.BTC, 2, 2));
  }

  private MvcResult assign(UUID exchangeId, AssetCode asset) throws Exception {
    return mockMvc.perform(put("/internal/v1/exchanges/{exchangeId}/deposit-address", exchangeId)
      .contentType(MediaType.APPLICATION_JSON)
      .content(json(new AssignDepositAddressRequest(asset)))).andReturn();
  }

  private DepositAddressPoolResponse pool(AssetCode asset) throws Exception {
    return read(mockMvc.perform(get("/internal/v1/deposit-address-pools/{asset}", asset)).andReturn(),
      DepositAddressPoolResponse.class);
  }
}
