package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

public record HoldingMoveDelay(Duration duration) {

  public HoldingMoveDelay {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("The holding-move delay must be positive, got " + duration);
    }
  }
}
