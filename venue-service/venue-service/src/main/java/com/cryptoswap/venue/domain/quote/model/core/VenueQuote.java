package com.cryptoswap.venue.domain.quote.model.core;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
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
  // limits: the minimum up, the maximum down. The network fee is the withdrawal fee of the receive
  // Asset.
  public static VenueQuote from(Pair pair, VenueMarket market, CryptoAmount withdrawalFee) {
    if (withdrawalFee.asset() != pair.receive()) {
      throw new IllegalArgumentException(
        "The network fee must be in %s, got %s".formatted(pair.receive(), withdrawalFee.asset()));
    }
    var sellsBase = sellsBase(pair, market);
    if (!market.trading()) {
      throw VenueUnavailableException.marketNotTrading(market.name());
    }
    var lastPrice = market.lastPrice();
    if (lastPrice.signum() <= 0) {
      throw VenueUnavailableException.noPositivePrice(market.name());
    }
    var send = pair.send();
    var minQuantity = market.minQuantity().value();
    var maxQuantity = market.maxQuantity().value();
    var minNotional = market.minNotional().value();
    var maxNotional = market.maxNotional().value();
    BigDecimal price;
    BigDecimal minimum;
    BigDecimal maximum;
    if (sellsBase) {
      price = lastPrice;
      minimum = minQuantity.max(minNotional.divide(lastPrice, MathContext.DECIMAL128));
      maximum = maxQuantity.min(maxNotional.divide(lastPrice, MathContext.DECIMAL128));
    } else {
      price = BigDecimal.ONE.divide(lastPrice, INVERTED_PRICE_SCALE, RoundingMode.DOWN);
      minimum = minNotional.max(minQuantity.multiply(lastPrice));
      maximum = maxNotional.min(maxQuantity.multiply(lastPrice));
    }
    var minimumAmount = CryptoAmount.roundedUp(minimum, send);
    var maximumAmount = CryptoAmount.roundedDown(maximum, send);
    if (!minimumAmount.isLessThan(maximumAmount)) {
      throw VenueUnavailableException.noAmountBetween(market.name(), minimumAmount, maximumAmount);
    }
    return new VenueQuote(pair, price.stripTrailingZeros(), minimumAmount, maximumAmount, market.takerFeeRate(),
      withdrawalFee);
  }

  // A fee the Venue reports more finely than its Asset allows is rounded up, so that it is never
  // understated.
  public static CryptoAmount networkFee(BigDecimal reported, Asset asset) {
    return CryptoAmount.roundedUp(reported, asset);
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
