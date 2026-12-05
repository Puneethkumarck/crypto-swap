package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// How long an emailed action token lets a Guest act after it is issued (ADR-0009, #41). The action secret the
// Guest's browser made has no such limit (ADR-0004). It is configuration, from one minute to one year: a bare number
// binds as milliseconds, and a lifetime that short would make every emailed link dead on arrival.
public record ActionTokenLifetime(Duration duration) {

  private static final Duration MINIMUM = Duration.ofMinutes(1);
  private static final Duration MAXIMUM = Duration.ofDays(365);

  public ActionTokenLifetime {
    Objects.requireNonNull(duration, "duration");
    if (duration.compareTo(MINIMUM) < 0 || duration.compareTo(MAXIMUM) > 0) {
      throw new IllegalArgumentException("An action token lifetime is from %s to %s, got %s"
        .formatted(MINIMUM, MAXIMUM, duration));
    }
  }
}
