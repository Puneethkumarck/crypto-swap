package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// How long the Exchange Workflow waits for venue-service's result for a Venue Order before the Exchange stops for an
// operator. It is configuration (ADR-0024).
public record VenueOrderTimeout(Duration duration) {

  public VenueOrderTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A Venue Order timeout is positive, got " + duration);
    }
  }
}
