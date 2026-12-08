package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

public record VenueOrderTimeout(Duration duration) {

  public VenueOrderTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A Venue Order timeout is positive, got " + duration);
    }
  }
}
