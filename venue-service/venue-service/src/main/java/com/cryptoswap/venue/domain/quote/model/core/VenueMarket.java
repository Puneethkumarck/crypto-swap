package com.cryptoswap.venue.domain.quote.model.core;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import java.util.Objects;

// A Venue market as the Venue reports it: the base Asset priced in the quote Asset, the quantity
// limits in the base Asset, the notional limits in the quote Asset and the taker fee rate.
public record VenueMarket(
  Asset base,
  Asset quote,
  boolean trading,
  BigDecimal lastPrice,
  CryptoAmount minQuantity,
  CryptoAmount maxQuantity,
  CryptoAmount minNotional,
  CryptoAmount maxNotional,
  BigDecimal takerFeeRate) {

  public VenueMarket {
    Objects.requireNonNull(base, "base");
    Objects.requireNonNull(quote, "quote");
    Objects.requireNonNull(lastPrice, "lastPrice");
    Objects.requireNonNull(takerFeeRate, "takerFeeRate");
    requireAsset("minQuantity", minQuantity, base);
    requireAsset("maxQuantity", maxQuantity, base);
    requireAsset("minNotional", minNotional, quote);
    requireAsset("maxNotional", maxNotional, quote);
  }

  // A limit the Venue reports more finely than its Asset allows is rounded inward, so that an
  // Exchange inside the rounded limits is inside the Venue's: a lower limit up, an upper limit down.
  public static CryptoAmount lowerLimit(BigDecimal reported, Asset asset) {
    return CryptoAmount.roundedUp(reported, asset);
  }

  public static CryptoAmount upperLimit(BigDecimal reported, Asset asset) {
    return CryptoAmount.roundedDown(reported, asset);
  }

  String name() {
    return base + "/" + quote;
  }

  private static void requireAsset(String name, CryptoAmount amount, Asset asset) {
    Objects.requireNonNull(amount, name);
    if (amount.asset() != asset) {
      throw new IllegalArgumentException("%s must be in %s, got %s".formatted(name, asset, amount.asset()));
    }
  }
}
