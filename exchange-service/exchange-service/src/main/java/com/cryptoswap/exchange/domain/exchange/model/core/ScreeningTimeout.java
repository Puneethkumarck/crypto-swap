package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

public record ScreeningTimeout(Duration duration) {

  public ScreeningTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A screening timeout is positive, got " + duration);
    }
  }
}
