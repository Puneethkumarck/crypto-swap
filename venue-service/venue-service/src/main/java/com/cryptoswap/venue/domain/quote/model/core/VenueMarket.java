package com.cryptoswap.venue.domain.quote.model.core;

import com.cryptoswap.venue.domain.common.model.Asset;
import java.math.BigDecimal;
import java.util.Objects;

// A Venue market as the Venue reports it: the base Asset priced in the quote Asset, the base
// quantity limits, the notional (quote Asset) limits and the taker fee rate.
public record VenueMarket(
  Asset base,
  Asset quote,
  boolean trading,
  BigDecimal lastPrice,
  BigDecimal minQuantity,
  BigDecimal maxQuantity,
  BigDecimal minNotional,
  BigDecimal maxNotional,
  BigDecimal takerFeeRate) {

  public VenueMarket {
    Objects.requireNonNull(base, "base");
    Objects.requireNonNull(quote, "quote");
    Objects.requireNonNull(lastPrice, "lastPrice");
    Objects.requireNonNull(minQuantity, "minQuantity");
    Objects.requireNonNull(maxQuantity, "maxQuantity");
    Objects.requireNonNull(minNotional, "minNotional");
    Objects.requireNonNull(maxNotional, "maxNotional");
    Objects.requireNonNull(takerFeeRate, "takerFeeRate");
  }

  String name() {
    return base + "/" + quote;
  }
}
