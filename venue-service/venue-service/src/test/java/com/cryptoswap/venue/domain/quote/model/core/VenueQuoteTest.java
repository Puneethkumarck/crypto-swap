package com.cryptoswap.venue.domain.quote.model.core;

import static com.cryptoswap.venue.test.fixtures.QuoteFixtures.BTC_USDT_MARKET;
import static com.cryptoswap.venue.test.fixtures.QuoteFixtures.HALTED_BTC_USDT_MARKET;
import static com.cryptoswap.venue.test.fixtures.QuoteFixtures.SOME_TAKER_FEE_RATE;
import static com.cryptoswap.venue.test.fixtures.QuoteFixtures.cryptoAmount;
import static com.cryptoswap.venue.test.fixtures.QuoteFixtures.venueMarket;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

// Prices and fee rates are compared by value: the Venue writes them with any number of zeros.
class VenueQuoteTest {

  @Test
  void shouldQuoteAPairInTheDirectionTheVenueListsIt() {
    // given
    var pair = new Pair(Asset.BTC, Asset.USDT);
    var expected = new VenueQuote(pair, new BigDecimal("50000"), cryptoAmount("0.0001", Asset.BTC),
      cryptoAmount("180", Asset.BTC), SOME_TAKER_FEE_RATE, cryptoAmount("1.5", Asset.USDT));

    // when
    var actual = VenueQuote.from(pair, BTC_USDT_MARKET, cryptoAmount("1.5", Asset.USDT));

    // then
    assertThat(actual).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(expected);
  }

  @Test
  void shouldQuoteAPairTheVenueListsTheOtherWayRound() {
    // given
    var pair = new Pair(Asset.USDT, Asset.BTC);
    var expected = new VenueQuote(pair, new BigDecimal("0.00002"), cryptoAmount("5", Asset.USDT),
      cryptoAmount("9000000", Asset.USDT), SOME_TAKER_FEE_RATE, cryptoAmount("0.0000071", Asset.BTC));

    // when
    var actual = VenueQuote.from(pair, BTC_USDT_MARKET, cryptoAmount("0.0000071", Asset.BTC));

    // then
    assertThat(actual).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(expected);
  }

  @Test
  void shouldTakeTheQuantityLimitsWhenTheyAreTighterThanTheNotionalLimits() {
    // given
    var market = venueMarket(Asset.ETH, Asset.BTC, "0.04", "0.001", "100", "0.00001", "9000000");
    var pair = new Pair(Asset.ETH, Asset.BTC);
    var expected = new VenueQuote(pair, new BigDecimal("0.04"), cryptoAmount("0.001", Asset.ETH),
      cryptoAmount("100", Asset.ETH), SOME_TAKER_FEE_RATE, cryptoAmount("1", Asset.BTC));

    // when
    var actual = VenueQuote.from(pair, market, cryptoAmount("1", Asset.BTC));

    // then
    assertThat(actual).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(expected);
  }

  @Test
  void shouldConvertTheQuantityLimitsIntoTheSendAssetOfAnInvertedPair() {
    // given
    var market = venueMarket(Asset.ETH, Asset.BTC, "0.04", "0.001", "100", "0.00001", "9000000");
    var pair = new Pair(Asset.BTC, Asset.ETH);
    var expected = new VenueQuote(pair, new BigDecimal("25"), cryptoAmount("0.00004", Asset.BTC),
      cryptoAmount("4", Asset.BTC), SOME_TAKER_FEE_RATE, cryptoAmount("1", Asset.ETH));

    // when
    var actual = VenueQuote.from(pair, market, cryptoAmount("1", Asset.ETH));

    // then
    assertThat(actual).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(expected);
  }

  @Test
  void shouldRoundTheMinimumUpAndTheMaximumDown() {
    // given
    var market = venueMarket(Asset.ETH, Asset.USDT, "3000", "0.0016666667", "0.3333333333", "5", "9000000");
    var pair = new Pair(Asset.USDT, Asset.ETH);
    var expected = new VenueQuote(pair, new BigDecimal("0.000333333333333333"), cryptoAmount("5.000001", Asset.USDT),
      cryptoAmount("999.999999", Asset.USDT), SOME_TAKER_FEE_RATE, cryptoAmount("0.000000000000000002", Asset.ETH));

    // when
    var actual = VenueQuote.from(pair, market, cryptoAmount("0.000000000000000002", Asset.ETH));

    // then
    assertThat(actual).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(expected);
  }

  @Test
  void shouldRoundADividedLimitInTheDirectionThatKeepsInsideTheVenueLimits() {
    // given
    var market = venueMarket(Asset.BTC, Asset.USDT, "30000", "0.00000001", "9000", "5", "10");
    var pair = new Pair(Asset.BTC, Asset.USDT);
    var expected = new VenueQuote(pair, new BigDecimal("30000"), cryptoAmount("0.00016667", Asset.BTC),
      cryptoAmount("0.00033333", Asset.BTC), SOME_TAKER_FEE_RATE, cryptoAmount("1", Asset.USDT));

    // when
    var actual = VenueQuote.from(pair, market, cryptoAmount("1", Asset.USDT));

    // then
    assertThat(actual).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(expected);
  }

  @Test
  void shouldInvertThePriceWithEighteenDecimalsRoundedDown() {
    // given
    var market = venueMarket(Asset.BTC, Asset.USDT, "3", "0.00001", "9000", "0.00001", "9000000");
    var pair = new Pair(Asset.USDT, Asset.BTC);
    var expected = new VenueQuote(pair, new BigDecimal("0.333333333333333333"), cryptoAmount("0.00003", Asset.USDT),
      cryptoAmount("27000", Asset.USDT), SOME_TAKER_FEE_RATE, cryptoAmount("1", Asset.BTC));

    // when
    var actual = VenueQuote.from(pair, market, cryptoAmount("1", Asset.BTC));

    // then
    assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
  }

  @Test
  void shouldReportAMarketThatIsNotTradingAsUnavailable() {
    // when / then
    assertThatThrownBy(
      () -> VenueQuote.from(new Pair(Asset.BTC, Asset.USDT), HALTED_BTC_USDT_MARKET, cryptoAmount("1", Asset.USDT)))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("The Venue's BTC/USDT market is not trading");
  }

  @Test
  void shouldReportAMarketWithoutAPositivePriceAsUnavailable() {
    // given
    var market = venueMarket(Asset.BTC, Asset.USDT, "0", "0.00001", "9000", "5", "9000000");

    // when / then
    assertThatThrownBy(() -> VenueQuote.from(new Pair(Asset.BTC, Asset.USDT), market, cryptoAmount("1", Asset.USDT)))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("The Venue's BTC/USDT market has no positive price");
  }

  @Test
  void shouldReportLimitsThatLeaveNoAmountAsUnavailable() {
    // given
    var market = venueMarket(Asset.BTC, Asset.USDT, "50000", "1", "1", "5", "9000000");

    // when / then
    assertThatThrownBy(() -> VenueQuote.from(new Pair(Asset.BTC, Asset.USDT), market, cryptoAmount("1", Asset.USDT)))
      .isInstanceOf(VenueUnavailableException.class)
      .hasMessage("The Venue's BTC/USDT limits leave no amount between 1 and 1 BTC");
  }

  @Test
  void shouldRefuseAMarketOfOtherAssets() {
    // when / then
    assertThatThrownBy(
      () -> VenueQuote.from(new Pair(Asset.ETH, Asset.USDC), BTC_USDT_MARKET, cryptoAmount("1", Asset.USDC)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The BTC/USDT market does not trade ETH for USDC");
  }

  @Test
  void shouldRefuseAMarketSharingOnlyOneAsset() {
    // when / then
    assertThatThrownBy(
      () -> VenueQuote.from(new Pair(Asset.BTC, Asset.ETH), BTC_USDT_MARKET, cryptoAmount("1", Asset.ETH)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The BTC/USDT market does not trade BTC for ETH");
  }

  // The Venue reports more decimals than the Asset has: inward for limits, up for a fee.
  @Test
  void shouldRoundReportedAmountsFinerThanTheirAsset() {
    // given
    var expected = List.of(cryptoAmount("5.000001", Asset.USDT), cryptoAmount("9000000", Asset.USDT),
      cryptoAmount("3.000001", Asset.USDT));

    // when
    var actual = List.of(VenueMarket.lowerLimit(new BigDecimal("5.0000001"), Asset.USDT),
      VenueMarket.upperLimit(new BigDecimal("9000000.0000009"), Asset.USDT),
      VenueQuote.networkFee(new BigDecimal("3.0000001"), Asset.USDT));

    // then
    assertThat(actual).isEqualTo(expected);
  }

  @Test
  void shouldRefuseANetworkFeeInAnotherAssetThanTheReceiveAsset() {
    // when / then
    assertThatThrownBy(() -> VenueQuote.from(new Pair(Asset.BTC, Asset.USDT), BTC_USDT_MARKET,
      cryptoAmount("1", Asset.BTC)))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("The network fee must be in USDT, got BTC");
  }

  @Test
  void shouldRefuseAMarketWhoseLimitsAreInTheWrongAsset() {
    // when / then
    assertThatThrownBy(() -> new VenueMarket(Asset.BTC, Asset.USDT, true, BigDecimal.ONE, cryptoAmount("1", Asset.BTC),
      cryptoAmount("2", Asset.BTC), cryptoAmount("5", Asset.BTC), cryptoAmount("9", Asset.USDT), SOME_TAKER_FEE_RATE))
      .isInstanceOf(IllegalArgumentException.class)
      .hasMessage("minNotional must be in USDT, got BTC");
  }
}
