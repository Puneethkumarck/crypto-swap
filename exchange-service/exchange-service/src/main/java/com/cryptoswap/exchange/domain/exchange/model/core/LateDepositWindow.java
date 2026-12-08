package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

public record LateDepositWindow(Duration duration) {

  public LateDepositWindow {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A late-deposit window is positive, got " + duration);
    }
  }
}
