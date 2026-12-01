package com.cryptoswap.exchange.domain.estimate.model.core;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.venueTermsBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class VenueTermsTest {

  @Test
  void shouldTakeTermsInThePairsAssets() {
    // given
    var expected = new VenueTerms(BTC_ETH, new BigDecimal("20"), cryptoAmount("0.0001", Asset.BTC),
      cryptoAmount("100", Asset.BTC), BigDecimal.ZERO, cryptoAmount("0", Asset.ETH));

    // when
    var actual = venueTermsBuilder().venueFeeRate(BigDecimal.ZERO).networkFee(cryptoAmount("0", Asset.ETH)).build();

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseLimitsOutsideTheSendAsset() {
    // when / then
    assertThatThrownBy(() -> venueTermsBuilder().venueMinimum(cryptoAmount("0.0001", Asset.ETH)).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("venueMinimum must be in BTC, got ETH");
    assertThatThrownBy(() -> venueTermsBuilder().venueMaximum(cryptoAmount("100", Asset.ETH)).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("venueMaximum must be in BTC, got ETH");
  }

  @Test
  void shouldRefuseANetworkFeeOutsideTheReceiveAsset() {
    // when / then
    assertThatThrownBy(() -> venueTermsBuilder().networkFee(cryptoAmount("0.001", Asset.BTC)).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("networkFee must be in ETH, got BTC");
  }

  @Test
  void shouldRefuseAPriceThatIsNotPositive() {
    // when / then
    assertThatThrownBy(() -> venueTermsBuilder().price(BigDecimal.ZERO).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The price must be positive, got 0");
  }

  @Test
  void shouldRefuseAFeeRateOutsideZeroToBelowOne() {
    // when / then
    assertThatThrownBy(() -> venueTermsBuilder().venueFeeRate(BigDecimal.ONE).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A fee rate is at least 0 and below 1, got 1");
    assertThatThrownBy(() -> venueTermsBuilder().venueFeeRate(new BigDecimal("-0.1")).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("A fee rate is at least 0 and below 1, got -0.1");
  }

  @Test
  void shouldRefuseANegativeNetworkFee() {
    // when / then
    assertThatThrownBy(() -> venueTermsBuilder().networkFee(cryptoAmount("-0.001", Asset.ETH)).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The network fee cannot be negative, got -0.001 ETH");
  }

  @Test
  void shouldRefuseAMinimumNotBelowTheMaximum() {
    // when / then
    assertThatThrownBy(() -> venueTermsBuilder().venueMinimum(cryptoAmount("100", Asset.BTC)).build())
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The Venue's minimum 100 BTC must be below its maximum 100 BTC");
  }
}
