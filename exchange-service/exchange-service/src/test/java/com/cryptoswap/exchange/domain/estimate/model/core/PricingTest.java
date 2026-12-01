package com.cryptoswap.exchange.domain.estimate.model.core;

import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_TERMS;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.SOME_MARGIN;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.cryptoAmount;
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
  private static final Limits LIMITS = new Limits(cryptoAmount("0.00010061", Asset.BTC),
    cryptoAmount("100", Asset.BTC));

  @Test
  void shouldRaiseTheMinimumToCoverTheNetworkFee() {
    // when
    var actual = PRICING.limits();

    // then
    assertThat(actual).isEqualTo(LIMITS);
  }

  @Test
  void shouldKeepTheVenueMinimumWhenItIsLarger() {
    // given
    var terms = new VenueTerms(BTC_ETH, new BigDecimal("20"), cryptoAmount("0.01", Asset.BTC),
      cryptoAmount("100", Asset.BTC), new BigDecimal("0.001"), cryptoAmount("0.001", Asset.ETH));

    // when
    var actual = new Pricing(terms, SOME_MARGIN).limits();

    // then
    assertThat(actual).isEqualTo(new Limits(cryptoAmount("0.01", Asset.BTC), cryptoAmount("100", Asset.BTC)));
  }

  @Test
  void shouldKeepTheVenueMinimumWhenThereIsNoNetworkFee() {
    // given
    var terms = new VenueTerms(BTC_ETH, new BigDecimal("20"), cryptoAmount("0.0001", Asset.BTC),
      cryptoAmount("100", Asset.BTC), new BigDecimal("0.001"), cryptoAmount("0", Asset.ETH));

    // when
    var actual = new Pricing(terms, SOME_MARGIN).limits();

    // then
    assertThat(actual.minimum()).isEqualTo(cryptoAmount("0.0001", Asset.BTC));
  }

  @Test
  void shouldReportAPairWithNoAmountBetweenItsLimitsAsUnavailable() {
    // given a network fee so large that covering it needs more than the Venue's maximum
    var terms = new VenueTerms(BTC_ETH, new BigDecimal("20"), cryptoAmount("0.0001", Asset.BTC),
      cryptoAmount("1", Asset.BTC), new BigDecimal("0.001"), cryptoAmount("10", Asset.ETH));

    // when / then
    assertThatThrownBy(() -> new Pricing(terms, SOME_MARGIN).limits())
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("No amount can be exchanged between the minimum 1.00603116 BTC and the maximum 1 BTC");
  }

  @Test
  void shouldEstimateAnAmountSent() {
    // given
    var expected = new Estimate(BTC_ETH, Side.SEND, cryptoAmount("0.5", Asset.BTC),
      cryptoAmount("9.93905", Asset.ETH), LIMITS);

    // when
    var actual = PRICING.estimate(new EnteredAmount(Side.SEND, cryptoAmount("0.5", Asset.BTC)));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRoundTheEstimateDown() {
    // given a price with more decimals than ETH, and no fee or Margin
    var terms = new VenueTerms(BTC_ETH, new BigDecimal("0.0000000000000000019"), cryptoAmount("0.0001", Asset.BTC),
      cryptoAmount("100", Asset.BTC), new BigDecimal("0"), cryptoAmount("0", Asset.ETH));
    var pricing = new Pricing(terms, new Margin(BigDecimal.ZERO));

    // when
    var actual = pricing.estimate(new EnteredAmount(Side.SEND, cryptoAmount("1", Asset.BTC)));

    // then 1 x 0.0000000000000000019 = 0.0000000000000000019, rounded down to 18 decimals
    assertThat(actual.receive()).isEqualTo(cryptoAmount("0.000000000000000001", Asset.ETH));
  }

  @Test
  void shouldGiveTheSendAmountForAnAmountToReceive() {
    // given
    var expected = new Estimate(BTC_ETH, Side.RECEIVE, cryptoAmount("0.50306588", Asset.BTC),
      cryptoAmount("10", Asset.ETH), LIMITS);

    // when
    var actual = PRICING.estimate(new EnteredAmount(Side.RECEIVE, cryptoAmount("10", Asset.ETH)));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldGiveASendAmountWhoseEstimateCoversTheAmountToReceive() {
    // given
    var receive = cryptoAmount("10", Asset.ETH);
    var send = PRICING.estimate(new EnteredAmount(Side.RECEIVE, receive)).send();

    // when
    var actual = PRICING.estimate(new EnteredAmount(Side.SEND, send)).receive();

    // then
    assertThat(actual.isLessThan(receive)).isFalse();
  }

  @Test
  void shouldRoundTripTheWorkedExample() {
    // when
    var actual = PRICING.estimate(new EnteredAmount(Side.RECEIVE, cryptoAmount("9.93905", Asset.ETH)));

    // then
    assertThat(actual.send()).isEqualTo(cryptoAmount("0.5", Asset.BTC));
  }

  @Test
  void shouldAcceptTheLimitsThemselves() {
    // when
    var atMinimum = PRICING.estimate(new EnteredAmount(Side.SEND, LIMITS.minimum()));
    var atMaximum = PRICING.estimate(new EnteredAmount(Side.SEND, LIMITS.maximum()));

    // then
    assertThat(atMinimum.receive().isLessThan(BTC_ETH_TERMS.networkFee())).isFalse();
    assertThat(atMaximum.send()).isEqualTo(LIMITS.maximum());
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
}
