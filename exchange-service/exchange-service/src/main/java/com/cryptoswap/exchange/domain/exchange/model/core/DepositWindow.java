package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// How long a Guest has to send the deposit after creating an Exchange; configuration (#3, story 77).
public record DepositWindow(Duration duration) {

  public DepositWindow {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A deposit window is positive, got " + duration);
    }
  }
}
