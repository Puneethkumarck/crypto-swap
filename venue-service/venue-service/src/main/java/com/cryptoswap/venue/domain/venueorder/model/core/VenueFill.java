package com.cryptoswap.venue.domain.venueorder.model.core;

import java.math.BigDecimal;
import java.util.Objects;

// A final order as the Venue reports it, before any rounding: the Venue's order ID, the amount of
// the send Asset sold, the gross proceeds in the receive Asset and the fee charged in it. None is
// negative.
public record VenueFill(String venueOrderReference, BigDecimal sold, BigDecimal proceeds, BigDecimal fee) {

  public VenueFill {
    Objects.requireNonNull(venueOrderReference, "venueOrderReference");
    requireNotNegative("sold", sold);
    requireNotNegative("proceeds", proceeds);
    requireNotNegative("fee", fee);
  }

  private static void requireNotNegative(String name, BigDecimal value) {
    Objects.requireNonNull(value, name);
    if (value.signum() < 0) {
      throw new IllegalArgumentException("%s must not be negative, got %s".formatted(name, value.toPlainString()));
    }
  }
}
