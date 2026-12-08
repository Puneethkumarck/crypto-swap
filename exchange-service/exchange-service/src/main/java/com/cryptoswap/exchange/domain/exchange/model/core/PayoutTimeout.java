package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

public record PayoutTimeout(Duration duration) {

  public PayoutTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A payout timeout is positive, got " + duration);
    }
  }
}
