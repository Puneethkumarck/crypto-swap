package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// How long the Exchange Workflow waits for a deposit screening decision before the Exchange stops for an operator.
// It is configuration (ADR-0024).
public record ScreeningTimeout(Duration duration) {

  public ScreeningTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A screening timeout is positive, got " + duration);
    }
  }
}
