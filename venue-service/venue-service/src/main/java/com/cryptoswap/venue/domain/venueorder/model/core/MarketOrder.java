package com.cryptoswap.venue.domain.venueorder.model.core;

import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.quote.model.core.Pair;
import java.util.Objects;

// A market order the Venue is asked to place or look up: sell the amount of the pair's send Asset
// for its receive Asset, under the client order ID the Venue keeps for it.
public record MarketOrder(String clientOrderId, Pair pair, CryptoAmount amount) {

  public MarketOrder {
    Objects.requireNonNull(clientOrderId, "clientOrderId");
    Objects.requireNonNull(pair, "pair");
    Objects.requireNonNull(amount, "amount");
    if (amount.asset() != pair.send()) {
      throw new IllegalArgumentException(
        "The amount must be in %s, got %s".formatted(pair.send(), amount.asset()));
    }
  }
}
