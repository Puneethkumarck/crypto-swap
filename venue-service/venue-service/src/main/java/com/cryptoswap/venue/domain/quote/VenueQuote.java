package com.cryptoswap.venue.domain.quote;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

// What an Estimate needs from the Venue for a pair. The price is the receive amount per one unit
// of the send Asset; the minimum and maximum are send amounts; the network fee is the cost of
// withdrawing the receive Asset.
public record VenueQuote(
  Pair pair,
  BigDecimal price,
  CryptoAmount minimum,
  CryptoAmount maximum,
  BigDecimal venueFeeRate,
  CryptoAmount networkFee) {

  private static final int INVERTED_PRICE_SCALE = 18;

  // Limits round to the send Asset's decimals so that the Exchange stays inside the Venue's
  // limits: the minimum up, the maximum down. The network fee rounds up.
  public static VenueQuote from(Pair pair, VenueMarket market, BigDecimal withdrawalFee) {
    var sellsBase = sellsBase(pair, market);
    if (!market.trading()) {
      throw new VenueUnavailableException("The Venue's %s market is not trading".formatted(market.name()));
    }
    var lastPrice = market.lastPrice();
    if (lastPrice.signum() <= 0) {
      throw new VenueUnavailableException("The Venue's %s market has no positive price".formatted(market.name()));
    }
    var send = pair.send();
    BigDecimal price;
    BigDecimal minimum;
    BigDecimal maximum;
    if (sellsBase) {
      price = lastPrice;
      minimum = market.minQuantity().max(market.minNotional().divide(lastPrice, MathContext.DECIMAL128));
      maximum = market.maxQuantity().min(market.maxNotional().divide(lastPrice, MathContext.DECIMAL128));
    } else {
      price = BigDecimal.ONE.divide(lastPrice, INVERTED_PRICE_SCALE, RoundingMode.DOWN);
      minimum = market.minNotional().max(market.minQuantity().multiply(lastPrice));
      maximum = market.maxNotional().min(market.maxQuantity().multiply(lastPrice));
    }
    var minimumAmount = CryptoAmount.roundedUp(minimum, send);
    var maximumAmount = CryptoAmount.roundedDown(maximum, send);
    if (!minimumAmount.isLessThan(maximumAmount)) {
      throw new VenueUnavailableException("The Venue's %s limits leave no amount between %s and %s %s".formatted(
        market.name(), minimumAmount.value().toPlainString(), maximumAmount.value().toPlainString(), send));
    }
    return new VenueQuote(pair, price.stripTrailingZeros(), minimumAmount, maximumAmount, market.takerFeeRate(),
      CryptoAmount.roundedUp(withdrawalFee, pair.receive()));
  }

  private static boolean sellsBase(Pair pair, VenueMarket market) {
    if (isMarket(market, pair.send(), pair.receive())) {
      return true;
    }
    if (isMarket(market, pair.receive(), pair.send())) {
      return false;
    }
    throw new IllegalArgumentException("The %s market does not trade %s for %s".formatted(
      market.name(), pair.send(), pair.receive()));
  }

  private static boolean isMarket(VenueMarket market, Asset base, Asset quote) {
    return market.base() == base && market.quote() == quote;
  }
}
