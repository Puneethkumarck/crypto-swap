package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// How long an Exchange waits in Refund Pending with no Refund Address before its deposit is moved to the holding wallet
// (#34, ADR-0004), from the time it entered Refund Pending. Configuration; 7 days by default.
public record HoldingMoveDelay(Duration duration) {

  public HoldingMoveDelay {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("The holding-move delay must be positive, got " + duration);
    }
  }
}
