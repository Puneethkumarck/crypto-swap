package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

public record RefundTimeout(Duration duration) {

  public RefundTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A refund timeout is positive, got " + duration);
    }
  }
}
