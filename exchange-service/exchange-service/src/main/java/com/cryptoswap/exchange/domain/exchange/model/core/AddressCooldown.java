package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// How long an Exchange keeps its Deposit Address once it is finished with it, before the address returns to the pool
// (ADR-0004, #33). It is configuration (#3, story 77), 7 days by default.
public record AddressCooldown(Duration duration) {

  public AddressCooldown {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A Deposit Address cooldown is positive, got " + duration);
    }
  }
}
