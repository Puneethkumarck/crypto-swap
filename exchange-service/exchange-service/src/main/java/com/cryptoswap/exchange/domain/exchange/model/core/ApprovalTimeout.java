package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

public record ApprovalTimeout(Duration duration) {

  public ApprovalTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("An approval timeout is positive, got " + duration);
    }
  }
}
