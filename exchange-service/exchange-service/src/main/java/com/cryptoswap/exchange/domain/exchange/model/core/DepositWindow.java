package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

public record DepositWindow(Duration duration) {

  public DepositWindow {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A deposit window is positive, got " + duration);
    }
  }
}
