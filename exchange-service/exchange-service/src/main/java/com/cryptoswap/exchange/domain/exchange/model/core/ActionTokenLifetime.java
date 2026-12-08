package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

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
