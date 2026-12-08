package com.cryptoswap.venue.domain.venueorder.model.core;

import java.math.BigDecimal;
import java.util.Objects;

public record VenueFill(String venueOrderReference, BigDecimal sold, BigDecimal proceeds, BigDecimal fee,
  BigDecimal tradableRemainder) {

  public VenueFill {
    Objects.requireNonNull(venueOrderReference, "venueOrderReference");
    requireNotNegative("sold", sold);
    requireNotNegative("proceeds", proceeds);
    requireNotNegative("fee", fee);
    requireNotNegative("tradableRemainder", tradableRemainder);
    sold = sold.stripTrailingZeros();
    proceeds = proceeds.stripTrailingZeros();
    fee = fee.stripTrailingZeros();
    tradableRemainder = tradableRemainder.stripTrailingZeros();
  }

  private static void requireNotNegative(String name, BigDecimal value) {
    Objects.requireNonNull(value, name);
    if (value.signum() < 0) {
      throw new IllegalArgumentException("%s must not be negative, got %s".formatted(name, value.toPlainString()));
    }
  }
}
