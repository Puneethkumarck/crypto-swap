package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// How long an emailed action token lets a Guest act after it is issued (ADR-0009, #41). The action secret the
// Guest's browser made has no such limit (ADR-0004). It is configuration.
public record ActionTokenLifetime(Duration duration) {

  public ActionTokenLifetime {
    Objects.requireNonNull(duration, "duration");
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("An action token lifetime is positive, got " + duration);
    }
  }
}
