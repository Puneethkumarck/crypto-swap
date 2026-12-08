package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

public record VenueCreditTimeout(Duration duration) {

  public VenueCreditTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A Venue credit timeout is positive, got " + duration);
    }
  }
}
