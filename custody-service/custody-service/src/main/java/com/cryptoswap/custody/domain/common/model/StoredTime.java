package com.cryptoswap.custody.domain.common.model;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

public final class StoredTime {

  private StoredTime() {
  }

  public static Instant now(Clock clock) {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
