package com.cryptoswap.exchange.domain.estimate.model.core;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_LIMITS;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_RECEIVE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_SEND_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_TERMS;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.SOME_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.venueTermsBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.AboveMaximumException;
import com.cryptoswap.exchange.domain.exceptions.BelowMinimumException;
import com.cryptoswap.exchange.domain.exceptions.VenueUnavailableException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

// The guest-estimate spec's worked example: k = 20 x (1 - 0.001) x (1 - 0.005) = 19.8801.
class PricingTest {

  private static final Pricing PRICING = new Pricing(BTC_ETH_TERMS, SOME_MARGIN);

  @Test
  void shouldRaiseTheMinimumToCoverTheNetworkFee() {
    // when
    var actual = PRICING.limits();

    // then
    assertThat(actual).isEqualTo(BTC_ETH_LIMITS);
  }

  @Test
  void shouldKeepTheVenueMinimumWhenItIsLarger() {
    // given
    var pricing = new Pricing(venueTermsBuilder().venueMinimum(cryptoAmount("0.01", Asset.BTC)).build(), SOME_MARGIN);

    // when
    var actual = pricing.limits();

    // then
    assertThat(actual).isEqualTo(new Limits(cryptoAmount("0.01", Asset.BTC), cryptoAmount("100", Asset.BTC)));
  }

  @Test
  void shouldKeepTheVenueMinimumWhenThereIsNoNetworkFee() {
    // given
    var pricing = new Pricing(venueTermsBuilder().networkFee(cryptoAmount("0", Asset.ETH)).build(), SOME_MARGIN);

    // when
    var actual = pricing.limits();

    // then
    assertThat(actual).isEqualTo(new Limits(cryptoAmount("0.0001", Asset.BTC), cryptoAmount("100", Asset.BTC)));
  }

  @Test
  void shouldReportAPairWithNoAmountBetweenItsLimitsAsUnavailable() {
    // given a network fee that needs more than the Venue's maximum to cover
    var pricing = new Pricing(venueTermsBuilder().venueMaximum(cryptoAmount("1", Asset.BTC))
      .networkFee(cryptoAmount("10", Asset.ETH)).build(), SOME_MARGIN);

    // when / then
    assertThatThrownBy(pricing::limits)
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("No amount can be exchanged between the minimum 1.00603116 BTC and the maximum 1 BTC");
  }

  @Test
  void shouldEstimateAnAmountSent() {
    // when
    var actual = PRICING.estimate(new EnteredAmount(Side.SEND, cryptoAmount("0.5", Asset.BTC)));

    // then
    assertThat(actual).isEqualTo(BTC_ETH_SEND_ESTIMATE);
  }

  // A price finer than ETH's 18 decimals, with no fee or Margin: 1 x 0.0000000000000000019 ETH is
  // rounded down.
  @Test
  void shouldRoundTheEstimateDown() {
    // given
    var terms = venueTermsBuilder().price(new BigDecimal("0.0000000000000000019")).venueFeeRate(BigDecimal.ZERO)
      .networkFee(cryptoAmount("0", Asset.ETH)).build();
    var pricing = new Pricing(terms, new Margin(BigDecimal.ZERO));
    var expected = new Estimate(BTC_ETH, Side.SEND, cryptoAmount("1", Asset.BTC),
      cryptoAmount("0.000000000000000001", Asset.ETH),
      new Limits(cryptoAmount("0.0001", Asset.BTC), cryptoAmount("100", Asset.BTC)));

    // when
    var actual = pricing.estimate(new EnteredAmount(Side.SEND, cryptoAmount("1", Asset.BTC)));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldGiveTheSendAmountForAnAmountToReceive() {
    // when
    var actual = PRICING.estimate(new EnteredAmount(Side.RECEIVE, cryptoAmount("10", Asset.ETH)));

    // then
    assertThat(actual).isEqualTo(BTC_ETH_RECEIVE_ESTIMATE);
  }

  // The send amount answered for 10 ETH, 0.50306588 BTC, gives an Estimate of at least 10 ETH.
  @Test
  void shouldGiveASendAmountWhoseEstimateCoversTheAmountToReceive() {
    // given
    var send = BTC_ETH_RECEIVE_ESTIMATE.send();
    var expected = new Estimate(BTC_ETH, Side.SEND, send, cryptoAmount("10.000000000988", Asset.ETH), BTC_ETH_LIMITS);

    // when
    var actual = PRICING.estimate(new EnteredAmount(Side.SEND, send));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRoundTripTheWorkedExample() {
    // given
    var expected = new Estimate(BTC_ETH, Side.RECEIVE, cryptoAmount("0.5", Asset.BTC),
      cryptoAmount("9.93905", Asset.ETH), BTC_ETH_LIMITS);

    // when
    var actual = PRICING.estimate(new EnteredAmount(Side.RECEIVE, cryptoAmount("9.93905", Asset.ETH)));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldAcceptTheMinimum() {
    // given
    var expected = new Estimate(BTC_ETH, Side.SEND, BTC_ETH_LIMITS.minimum(), cryptoAmount("0.001000136861", Asset.ETH),
      BTC_ETH_LIMITS);

    // when
    var actual = PRICING.estimate(new EnteredAmount(Side.SEND, BTC_ETH_LIMITS.minimum()));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldAcceptTheMaximum() {
    // given
    var expected = new Estimate(BTC_ETH, Side.SEND, BTC_ETH_LIMITS.maximum(), cryptoAmount("1988.009", Asset.ETH),
      BTC_ETH_LIMITS);

    // when
    var actual = PRICING.estimate(new EnteredAmount(Side.SEND, BTC_ETH_LIMITS.maximum()));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseASendAmountBelowTheMinimum() {
    // when / then
    assertThatThrownBy(() -> PRICING.estimate(new EnteredAmount(Side.SEND, cryptoAmount("0.0001", Asset.BTC))))
      .isInstanceOf(BelowMinimumException.class)
      .hasMessage("The amount to send is below the minimum of 0.00010061 BTC");
  }

  @Test
  void shouldRefuseASendAmountAboveTheMaximum() {
    // when / then
    assertThatThrownBy(() -> PRICING.estimate(
      new EnteredAmount(Side.SEND, cryptoAmount("100.00000001", Asset.BTC))))
      .isInstanceOf(AboveMaximumException.class)
      .hasMessage("The amount to send is above the maximum of 100 BTC");
  }

  @Test
  void shouldRefuseAnAmountToReceiveThatNeedsMoreThanTheMaximum() {
    // when / then
    assertThatThrownBy(() -> PRICING.estimate(new EnteredAmount(Side.RECEIVE, cryptoAmount("2000", Asset.ETH))))
      .isInstanceOf(AboveMaximumException.class)
      .hasMessage("The amount to send is above the maximum of 100 BTC");
  }

  @Test
  void shouldRefuseAnAmountToReceiveThatNeedsLessThanTheMinimum() {
    // when / then
    assertThatThrownBy(() -> PRICING.estimate(new EnteredAmount(Side.RECEIVE,
      cryptoAmount("0.000000000000000001", Asset.ETH))))
      .isInstanceOf(BelowMinimumException.class)
      .hasMessage("The amount to send is below the minimum of 0.00010061 BTC");
  }

  @Test
  void shouldRefuseAnAmountInAnotherAssetThanItsSide() {
    // when / then
    assertThatThrownBy(() -> PRICING.estimate(new EnteredAmount(Side.RECEIVE, cryptoAmount("10", Asset.BTC))))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An amount to receive of BTC to ETH must be in ETH, got 10 BTC");
    assertThatThrownBy(() -> PRICING.estimate(new EnteredAmount(Side.SEND, cryptoAmount("1", Asset.ETH))))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("An amount to send of BTC to ETH must be in BTC, got 1 ETH");
  }
}
