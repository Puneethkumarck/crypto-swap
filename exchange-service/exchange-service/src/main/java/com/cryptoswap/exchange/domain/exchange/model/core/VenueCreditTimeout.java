package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// How long the Exchange Workflow waits for venue-service to report the Venue's credit of the sweep before the
// Exchange stops for an operator. It is configuration (ADR-0024).
public record VenueCreditTimeout(Duration duration) {

  public VenueCreditTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A Venue credit timeout is positive, got " + duration);
    }
  }
}
