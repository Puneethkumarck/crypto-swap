package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// How long the Exchange Workflow waits for custody-service's result for the sweep before the Exchange stops for an
// operator. It is configuration (ADR-0024).
public record SweepTimeout(Duration duration) {

  public SweepTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A sweep timeout is positive, got " + duration);
    }
  }
}
