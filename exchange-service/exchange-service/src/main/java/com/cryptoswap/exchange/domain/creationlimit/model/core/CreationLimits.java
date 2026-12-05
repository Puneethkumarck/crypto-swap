package com.cryptoswap.exchange.domain.creationlimit.model.core;

import java.time.Duration;
import java.util.Objects;

// How many Exchanges one IP key may create (#46): at most maxAttempts creation attempts within window, and at most
// maxOpen Exchanges waiting for their first deposit at once.
public record CreationLimits(int maxAttempts, Duration window, int maxOpen) {

  public CreationLimits {
    Objects.requireNonNull(window, "window");
    if (maxAttempts < 1) {
      throw new IllegalArgumentException("The creation rate limit must allow at least 1 attempt");
    }
    if (window.isNegative() || window.isZero()) {
      throw new IllegalArgumentException("The creation rate limit's window must be positive");
    }
    if (maxOpen < 1) {
      throw new IllegalArgumentException("The cap on Exchanges waiting for a deposit must be at least 1");
    }
  }
}
