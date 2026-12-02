package com.cryptoswap.custody.application.controller.networkfee;

import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.BTC_COIN;
import static com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs.ETH_COIN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.cryptoswap.custody.api.model.ApiError;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.infrastructure.client.bitgo.BitGoFeeEstimateResponse;
import com.cryptoswap.custody.test.RestControllerAbstractTest;
import com.cryptoswap.custody.test.WireMockHolder;
import com.cryptoswap.custody.test.stubs.bitgo.BitGoStubs;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

class InternalNetworkFeeControllerIntegrationTest extends RestControllerAbstractTest {

  private final BitGoStubs bitGo;

  @Autowired
  InternalNetworkFeeControllerIntegrationTest(ObjectMapper objectMapper, MockMvc mockMvc) {
    super(objectMapper, mockMvc);
    this.bitGo = new BitGoStubs(objectMapper, WireMockHolder.server());
  }

  @Test
  void shouldAnswerTheFeeOfABitcoinTransfer() throws Exception {
    // given
    bitGo.stubFeeEstimate(BTC_COIN, new BitGoFeeEstimateResponse(BigInteger.valueOf(20_000), null, null));

    // when
    var result = estimate("BTC");

    // then
    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(read(result, NetworkFeeResponse.class)).isEqualTo(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC,
      new BigDecimal("0.00005")));
  }

  @Test
  void shouldAnswerTheFeeOfAnErc20TransferInEth() throws Exception {
    // given
    bitGo.stubFeeEstimate(ETH_COIN, new BitGoFeeEstimateResponse(null, new BigInteger("420000000000000"),
      BigInteger.valueOf(21_000)));

    // when
    var result = estimate("USDT_ERC20");

    // then
    assertThat(read(result, NetworkFeeResponse.class)).isEqualTo(new NetworkFeeResponse(AssetCode.USDT_ERC20,
      AssetCode.ETH, new BigDecimal("0.003")));
  }

  @Test
  void shouldRefuseAnUnknownAsset() throws Exception {
    // when
    var result = estimate("DOGE");

    // then
    assertApiError(result, 400, new ApiError("CSW-CUS-0001", "Bad Request", "The request is not valid",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0001", Map.of("asset", List.of("is not a supported value: DOGE")))));
  }

  @Test
  void shouldAnswer503WhenTheVendorIsUnavailable() throws Exception {
    // given
    bitGo.stubFeeEstimate(BTC_COIN, HttpStatus.SERVICE_UNAVAILABLE);

    // when
    var result = estimate("BTC");

    // then
    assertApiError(result, 503, new ApiError("CSW-CUS-0006", "Service Unavailable",
      "A service custody-service depends on is unavailable; try again later",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0006", Map.of())));
  }

  // ADR-0019: a vendor 4xx refuses our own configuration.
  @Test
  void shouldAnswerASanitised500WhenTheVendorRefusesTheEstimate() throws Exception {
    // given
    bitGo.stubFeeEstimate(BTC_COIN, HttpStatus.BAD_REQUEST);

    // when
    var result = estimate("BTC");

    // then
    assertApiError(result, 500, new ApiError("CSW-CUS-0004", "Internal Server Error", "Internal Server Error",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0004", Map.of())));
  }

  // ADR-0019: an estimate without the rate the Asset's network needs, or one that cannot be read, is unavailable.
  @ParameterizedTest
  @ValueSource(strings = {"{}", "not json"})
  void shouldAnswerUnavailableWhenTheVendorBreaksTheEstimate(String answer) throws Exception {
    // given
    bitGo.stubFeeEstimateAnswering(ETH_COIN, answer);

    // when
    var result = estimate("ETH");

    // then
    assertApiError(result, 503, new ApiError("CSW-CUS-0006", "Service Unavailable",
      "A service custody-service depends on is unavailable; try again later",
      new ApiError.Detail(ERROR_DOCS + "CSW-CUS-0006", Map.of())));
  }

  private MvcResult estimate(String asset) throws Exception {
    return mockMvc.perform(get("/internal/v1/network-fees/{asset}", asset)).andReturn();
  }
}
