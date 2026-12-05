package com.cryptoswap.exchange.infrastructure.client.custody;

import static com.cryptoswap.exchange.test.fixtures.CustodyServiceFixtures.custodyApiError;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exceptions.DependencyRefusedException;
import com.cryptoswap.exchange.domain.exceptions.DependencyUnavailableException;
import com.cryptoswap.exchange.domain.exchange.RefundFeeProvider;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

// custody-service's network fee estimate for the refund of an Exchange's deposit (#30), read once per call: the
// Exchange Workflow bounds the retries (ADR-0024). A 4xx and an answer that cannot be used are refusals, which it does
// not retry; every other failure is custody-service being unavailable.
class CustodyServiceRefundFeeAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final String UNUSABLE = "custody-service gave an answer that cannot be used: a network fee that is "
    + "missing, not positive, for another Asset or with too many decimals";

  private final RefundFeeProvider refundFees;

  @Autowired
  CustodyServiceRefundFeeAdapterIntegrationTest(ObjectMapper objectMapper, RefundFeeProvider refundFees) {
    super(objectMapper);
    this.refundFees = refundFees;
  }

  @Test
  void shouldAnswerTheEstimateInTheAsset() {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.ETH, AssetCode.ETH, new BigDecimal("0.0004")));

    // when
    var actual = refundFees.refundFeeOf(Asset.ETH);

    // then
    assertThat(actual).isEqualTo(new CryptoAmount(new BigDecimal("0.0004"), Asset.ETH));
    assertThat(custodyService.networkFeeEstimates(AssetCode.ETH)).isEqualTo(1);
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "{\"asset\": \"BTC\", \"feeAsset\": \"BTC\"}",
    "{\"asset\": \"BTC\", \"feeAsset\": \"BTC\", \"fee\": 0}",
    "{\"asset\": \"BTC\", \"feeAsset\": \"ETH\", \"fee\": 0.00005}",
    "{\"asset\": \"ETH\", \"feeAsset\": \"ETH\", \"fee\": 0.00005}",
    "{\"asset\": \"BTC\", \"feeAsset\": \"BTC\", \"fee\": 0.000000001}"})
  void shouldBeRefusedOnAnAnswerThatCannotBeUsedAfterOneCall(String body) {
    // given
    custodyService.stubNetworkFeeBody(AssetCode.BTC, 200, body);

    // when / then
    assertThatThrownBy(() -> refundFees.refundFeeOf(Asset.BTC))
      .isExactlyInstanceOf(DependencyRefusedException.class)
      .hasMessage(UNUSABLE);
    assertThat(custodyService.networkFeeEstimates(AssetCode.BTC)).isEqualTo(1);
  }

  @Test
  void shouldBeRefusedOnAClientErrorAfterOneCall() {
    // given
    custodyService.stubNetworkFeeError(AssetCode.BTC, 400, custodyApiError("CSW-CUS-0001", "Bad Request"));

    // when / then
    assertThatThrownBy(() -> refundFees.refundFeeOf(Asset.BTC))
      .isExactlyInstanceOf(DependencyRefusedException.class)
      .hasMessage("custody-service refused the call with 400");
    assertThat(custodyService.networkFeeEstimates(AssetCode.BTC)).isEqualTo(1);
  }

  @Test
  void shouldBeUnavailableWhenCustodyServiceFailsAfterOneCall() {
    // given
    custodyService.stubNetworkFeeError(AssetCode.ETH, 500, custodyApiError("CSW-CUS-0004", "Internal Server Error"));

    // when / then
    assertThatThrownBy(() -> refundFees.refundFeeOf(Asset.ETH))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("custody-service answered 500");
    assertThat(custodyService.networkFeeEstimates(AssetCode.ETH)).isEqualTo(1);
  }

  @Test
  void shouldBeUnavailableWhenTheCustodyVendorIs() {
    // given
    custodyService.stubNetworkFeeError(AssetCode.BTC, 503, custodyApiError("CSW-CUS-0006", "Service Unavailable"));

    // when / then
    assertThatThrownBy(() -> refundFees.refundFeeOf(Asset.BTC))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("custody-service reports its vendor unavailable");
  }

  @Test
  void shouldBeUnavailableWhenTheConnectionBreaks() {
    // given
    custodyService.stubNetworkFeeFault(AssetCode.BTC);

    // when / then
    assertThatThrownBy(() -> refundFees.refundFeeOf(Asset.BTC))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("custody-service gave no answer");
  }
}
