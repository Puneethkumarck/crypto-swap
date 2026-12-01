package com.cryptoswap.exchange.domain.estimate.model.core;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class VenueTermsTest {

  private static VenueTerms terms(String price, CryptoAmount minimum, CryptoAmount maximum, String feeRate,
    CryptoAmount networkFee) {
    return new VenueTerms(BTC_ETH, new BigDecimal(price), minimum, maximum, new BigDecimal(feeRate), networkFee);
  }

  @Test
  void shouldTakeTermsInThePairsAssets() {
    // when
    var actual = terms("20", cryptoAmount("0.0001", Asset.BTC), cryptoAmount("100", Asset.BTC), "0",
      cryptoAmount("0", Asset.ETH));

    // then
    assertThat(actual.pair()).isEqualTo(BTC_ETH);
  }

  @Test
  void shouldRefuseLimitsOutsideTheSendAsset() {
    // when / then
    assertThatThrownBy(() -> terms("20", cryptoAmount("0.0001", Asset.ETH), cryptoAmount("100", Asset.BTC), "0.001",
      cryptoAmount("0.001", Asset.ETH)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("venueMinimum must be in BTC, got ETH");
    assertThatThrownBy(() -> terms("20", cryptoAmount("0.0001", Asset.BTC), cryptoAmount("100", Asset.ETH), "0.001",
      cryptoAmount("0.001", Asset.ETH)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("venueMaximum must be in BTC, got ETH");
  }

  @Test
  void shouldRefuseANetworkFeeOutsideTheReceiveAsset() {
    // when / then
    assertThatThrownBy(() -> terms("20", cryptoAmount("0.0001", Asset.BTC), cryptoAmount("100", Asset.BTC), "0.001",
      cryptoAmount("0.001", Asset.BTC)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("networkFee must be in ETH, got BTC");
  }

  @Test
  void shouldRefuseAPriceThatIsNotPositive() {
    // when / then
    assertThatThrownBy(() -> terms("0", cryptoAmount("0.0001", Asset.BTC), cryptoAmount("100", Asset.BTC), "0.001",
      cryptoAmount("0.001", Asset.ETH)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The price must be positive, got 0");
  }

  @Test
  void shouldRefuseAFeeRateOutsideZeroToBelowOne() {
    // when / then
    assertThatThrownBy(() -> terms("20", cryptoAmount("0.0001", Asset.BTC), cryptoAmount("100", Asset.BTC), "1",
      cryptoAmount("0.001", Asset.ETH)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A fee rate is at least 0 and below 1, got 1");
    assertThatThrownBy(() -> terms("20", cryptoAmount("0.0001", Asset.BTC), cryptoAmount("100", Asset.BTC), "-0.1",
      cryptoAmount("0.001", Asset.ETH)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A fee rate is at least 0 and below 1, got -0.1");
  }

  @Test
  void shouldRefuseANegativeNetworkFee() {
    // when / then
    assertThatThrownBy(() -> terms("20", cryptoAmount("0.0001", Asset.BTC), cryptoAmount("100", Asset.BTC), "0.001",
      cryptoAmount("-0.001", Asset.ETH)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The network fee cannot be negative, got -0.001 ETH");
  }

  @Test
  void shouldRefuseAMinimumNotBelowTheMaximum() {
    // when / then
    assertThatThrownBy(() -> terms("20", cryptoAmount("100", Asset.BTC), cryptoAmount("100", Asset.BTC), "0.001",
      cryptoAmount("0.001", Asset.ETH)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The Venue's minimum 100 BTC must be below its maximum 100 BTC");
  }
}
