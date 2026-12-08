package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

public record AddressCooldown(Duration duration) {

  public AddressCooldown {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A Deposit Address cooldown is positive, got " + duration);
    }
  }
}
