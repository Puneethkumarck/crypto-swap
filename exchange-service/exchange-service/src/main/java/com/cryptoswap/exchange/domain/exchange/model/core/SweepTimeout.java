package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

public record SweepTimeout(Duration duration) {

  public SweepTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A sweep timeout is positive, got " + duration);
    }
  }
}
