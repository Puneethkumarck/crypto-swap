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
import com.cryptoswap.exchange.domain.unassigneddeposit.NetworkFeeProvider;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

// custody-service's network fee estimate for the return of an unassigned deposit (#44), classified as the address
// adapter classifies its answers (ADR-0019) and tried three times while custody-service is unavailable.
class CustodyServiceNetworkFeeAdapterIntegrationTest extends FullContextIntegrationTest {

  private static final String UNUSABLE = "custody-service gave an answer that cannot be used: a network fee that is "
    + "missing, not positive, for another Asset or with too many decimals";

  private final NetworkFeeProvider networkFees;

  @Autowired
  CustodyServiceNetworkFeeAdapterIntegrationTest(ObjectMapper objectMapper, NetworkFeeProvider networkFees) {
    super(objectMapper);
    this.networkFees = networkFees;
  }

  @Test
  void shouldAnswerTheEstimateInTheAsset() {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.00005")));

    // when
    var actual = networkFees.estimate(Asset.BTC);

    // then
    assertThat(actual).isEqualTo(new CryptoAmount(new BigDecimal("0.00005"), Asset.BTC));
    assertThat(custodyService.networkFeeEstimates(AssetCode.BTC)).isEqualTo(1);
  }

  @ParameterizedTest
  @ValueSource(strings = {
    "{\"asset\": \"BTC\", \"feeAsset\": \"BTC\"}",
    "{\"asset\": \"BTC\", \"feeAsset\": \"BTC\", \"fee\": 0}",
    "{\"asset\": \"BTC\", \"feeAsset\": \"BTC\", \"fee\": -0.00005}",
    "{\"asset\": \"BTC\", \"feeAsset\": \"ETH\", \"fee\": 0.00005}",
    "{\"asset\": \"ETH\", \"feeAsset\": \"ETH\", \"fee\": 0.00005}",
    "{\"asset\": \"BTC\", \"feeAsset\": \"BTC\", \"fee\": 0.000000001}"})
  void shouldBeUnavailableOnAnAnswerThatCannotBeUsedAfterThreeTries(String body) {
    // given
    custodyService.stubNetworkFeeBody(AssetCode.BTC, 200, body);

    // when / then
    assertThatThrownBy(() -> networkFees.estimate(Asset.BTC))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage(UNUSABLE);
    assertThat(custodyService.networkFeeEstimates(AssetCode.BTC)).isEqualTo(3);
  }

  @Test
  void shouldBeUnavailableWhenCustodyServiceFailsAfterThreeTries() {
    // given
    custodyService.stubNetworkFeeError(AssetCode.ETH, 500, custodyApiError("CSW-CUS-0004", "Internal Server Error"));

    // when / then
    assertThatThrownBy(() -> networkFees.estimate(Asset.ETH))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("custody-service answered 500");
    assertThat(custodyService.networkFeeEstimates(AssetCode.ETH)).isEqualTo(3);
  }

  @Test
  void shouldBeUnavailableWhenTheCustodyVendorIs() {
    // given
    custodyService.stubNetworkFeeError(AssetCode.BTC, 503, custodyApiError("CSW-CUS-0006", "Service Unavailable"));

    // when / then
    assertThatThrownBy(() -> networkFees.estimate(Asset.BTC))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("custody-service reports its vendor unavailable");
    assertThat(custodyService.networkFeeEstimates(AssetCode.BTC)).isEqualTo(3);
  }

  // The HTTP client sends a GET again by itself after a reset connection, so the tries are not counted here.
  @Test
  void shouldBeUnavailableWhenTheConnectionBreaks() {
    // given
    custodyService.stubNetworkFeeFault(AssetCode.BTC);

    // when / then
    assertThatThrownBy(() -> networkFees.estimate(Asset.BTC))
      .isInstanceOf(DependencyUnavailableException.class)
      .hasMessage("custody-service gave no answer");
  }

  @Test
  void shouldBeRefusedOnAClientErrorWithoutRetrying() {
    // given
    custodyService.stubNetworkFeeError(AssetCode.BTC, 400, custodyApiError("CSW-CUS-0001", "Bad Request"));

    // when / then
    assertThatThrownBy(() -> networkFees.estimate(Asset.BTC))
      .isInstanceOf(DependencyRefusedException.class)
      .hasMessage("custody-service refused the call with 400");
    assertThat(custodyService.networkFeeEstimates(AssetCode.BTC)).isEqualTo(1);
  }
}
