package com.cryptoswap.venue.domain.quote.model.core;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.VenueUnavailableException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

public record VenueQuote(
  Pair pair,
  BigDecimal price,
  CryptoAmount minimum,
  CryptoAmount maximum,
  BigDecimal venueFeeRate,
  CryptoAmount networkFee) {

  private static final int INVERTED_PRICE_SCALE = 18;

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
