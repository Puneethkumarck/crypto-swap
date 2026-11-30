package com.cryptoswap.venue.domain.quote;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class VenueQuoteTest {

  // BTCUSDT as Binance listed it on 2026-11-30, at a price of 50000.
  private static final VenueMarket BTC_USDT = new VenueMarket(Asset.BTC, Asset.USDT, true,
    new BigDecimal("50000.00000000"), new BigDecimal("0.00001000"), new BigDecimal("9000.00000000"),
    new BigDecimal("5.00000000"), new BigDecimal("9000000.00000000"), new BigDecimal("0.001"));

  @Test
  void shouldQuoteAPairInTheDirectionTheVenueListsIt() {
    // given
    var pair = new Pair(Asset.BTC, Asset.USDT);
    var expected = new VenueQuote(pair, new BigDecimal("50000"),
      amount("0.0001", Asset.BTC), amount("180", Asset.BTC), new BigDecimal("0.001"), amount("1.5", Asset.USDT));

    // when
    var actual = VenueQuote.from(pair, BTC_USDT, new BigDecimal("1.5"));

    // then
    assertThat(actual).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(expected);
  }

  @Test
  void shouldQuoteAPairTheVenueListsTheOtherWayRound() {
    // given
    var pair = new Pair(Asset.USDT, Asset.BTC);
    var expected = new VenueQuote(pair, new BigDecimal("0.00002"),
      amount("5", Asset.USDT), amount("9000000", Asset.USDT), new BigDecimal("0.001"),
      amount("0.0000071", Asset.BTC));

    // when
    var actual = VenueQuote.from(pair, BTC_USDT, new BigDecimal("0.0000071"));

    // then
    assertThat(actual).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(expected);
  }

  @Test
  void shouldTakeTheQuantityLimitsWhenTheyAreTighterThanTheNotionalLimits() {
    // given
    var market = new VenueMarket(Asset.ETH, Asset.BTC, true, new BigDecimal("0.04"), new BigDecimal("0.001"),
      new BigDecimal("100"), new BigDecimal("0.00001"), new BigDecimal("9000000"), new BigDecimal("0.001"));

    // when
    var direct = VenueQuote.from(new Pair(Asset.ETH, Asset.BTC), market, BigDecimal.ONE);
    var inverted = VenueQuote.from(new Pair(Asset.BTC, Asset.ETH), market, BigDecimal.ONE);

    // then
    assertThat(direct.minimum().value()).isEqualByComparingTo("0.001");
    assertThat(direct.maximum().value()).isEqualByComparingTo("100");
    assertThat(inverted.minimum().value()).isEqualByComparingTo("0.00004");
    assertThat(inverted.maximum().value()).isEqualByComparingTo("4");
    assertThat(inverted.price()).isEqualByComparingTo("25");
  }

  @Test
  void shouldRoundTheMinimumUpTheMaximumDownAndTheNetworkFeeUp() {
    // given
    var market = new VenueMarket(Asset.ETH, Asset.USDT, true, new BigDecimal("3000"), new BigDecimal("0.0001"),
      new BigDecimal("9000"), new BigDecimal("5.0000000001"), new BigDecimal("1000.0000009"), new BigDecimal("0.001"));

    // when
    var inverted = VenueQuote.from(new Pair(Asset.USDT, Asset.ETH), market, new BigDecimal("0.0000000000000000011"));

    // then
    assertThat(inverted.minimum().value()).isEqualByComparingTo("5.000001");
    assertThat(inverted.maximum().value()).isEqualByComparingTo("1000");
    assertThat(inverted.networkFee().value()).isEqualByComparingTo("0.000000000000000002");
  }

  @Test
  void shouldRoundADividedLimitInTheDirectionThatKeepsInsideTheVenueLimits() {
    // given
    var market = new VenueMarket(Asset.BTC, Asset.USDT, true, new BigDecimal("30000"), new BigDecimal("0.00000001"),
      new BigDecimal("9000"), new BigDecimal("5"), new BigDecimal("10"), new BigDecimal("0.001"));

    // when
    var direct = VenueQuote.from(new Pair(Asset.BTC, Asset.USDT), market, BigDecimal.ONE);

    // then
    assertThat(direct.minimum().value()).isEqualByComparingTo("0.00016667");
    assertThat(direct.maximum().value()).isEqualByComparingTo("0.00033333");
  }

  @Test
  void shouldInvertThePriceWithEighteenDecimalsRoundedDown() {
    // given
    var market = new VenueMarket(Asset.BTC, Asset.USDT, true, new BigDecimal("3"), new BigDecimal("0.00001"),
      new BigDecimal("9000"), new BigDecimal("0.00001"), new BigDecimal("9000000"), new BigDecimal("0.001"));

    // when
    var inverted = VenueQuote.from(new Pair(Asset.USDT, Asset.BTC), market, BigDecimal.ONE);

    // then
    assertThat(inverted.price()).isEqualTo(new BigDecimal("0.333333333333333333"));
  }

  @Test
  void shouldReportAMarketThatIsNotTradingAsUnavailable() {
    // given
    var halted = new VenueMarket(Asset.BTC, Asset.USDT, false, new BigDecimal("50000"), new BigDecimal("0.00001"),
      new BigDecimal("9000"), new BigDecimal("5"), new BigDecimal("9000000"), new BigDecimal("0.001"));

    // when / then
    assertThatThrownBy(() -> VenueQuote.from(new Pair(Asset.BTC, Asset.USDT), halted, BigDecimal.ONE))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("The Venue's BTC/USDT market is not trading");
  }

  @Test
  void shouldReportAMarketWithoutAPositivePriceAsUnavailable() {
    // given
    var market = new VenueMarket(Asset.BTC, Asset.USDT, true, BigDecimal.ZERO, new BigDecimal("0.00001"),
      new BigDecimal("9000"), new BigDecimal("5"), new BigDecimal("9000000"), new BigDecimal("0.001"));

    // when / then
    assertThatThrownBy(() -> VenueQuote.from(new Pair(Asset.BTC, Asset.USDT), market, BigDecimal.ONE))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("The Venue's BTC/USDT market has no positive price");
  }

  @Test
  void shouldReportLimitsThatLeaveNoAmountAsUnavailable() {
    // given
    var market = new VenueMarket(Asset.BTC, Asset.USDT, true, new BigDecimal("50000"), new BigDecimal("1"),
      new BigDecimal("1"), new BigDecimal("5"), new BigDecimal("9000000"), new BigDecimal("0.001"));

    // when / then
    assertThatThrownBy(() -> VenueQuote.from(new Pair(Asset.BTC, Asset.USDT), market, BigDecimal.ONE))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("The Venue's BTC/USDT limits leave no amount between 1 and 1 BTC");
  }

  @Test
  void shouldRefuseAMarketOfOtherAssets() {
    // when / then
    assertThatThrownBy(() -> VenueQuote.from(new Pair(Asset.ETH, Asset.USDC), BTC_USDT, BigDecimal.ONE))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The BTC/USDT market does not trade ETH for USDC");
  }

  @Test
  void shouldRefuseAMarketSharingOnlyOneAsset() {
    // when / then
    assertThatThrownBy(() -> VenueQuote.from(new Pair(Asset.BTC, Asset.ETH), BTC_USDT, BigDecimal.ONE))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The BTC/USDT market does not trade BTC for ETH");
  }

  private static CryptoAmount amount(String value, Asset asset) {
    return new CryptoAmount(new BigDecimal(value), asset);
  }
}
