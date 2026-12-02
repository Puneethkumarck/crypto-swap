package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// How long the Exchange Workflow waits for ledger-service's result for the deposit's Posting before the Exchange
// stops for an operator. It is configuration (ADR-0024).
public record PostingTimeout(Duration duration) {

  public PostingTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A posting timeout is positive, got " + duration);
    }
  }
}
