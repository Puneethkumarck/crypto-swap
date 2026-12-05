package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// How long the Exchange Workflow waits for venue-service's result for the payout before the Exchange stops for an
// operator. It is configuration (ADR-0024).
public record PayoutTimeout(Duration duration) {

  public PayoutTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A payout timeout is positive, got " + duration);
    }
  }
}
