package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

public record PostingTimeout(Duration duration) {

  public PostingTimeout {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A posting timeout is positive, got " + duration);
    }
  }
}
