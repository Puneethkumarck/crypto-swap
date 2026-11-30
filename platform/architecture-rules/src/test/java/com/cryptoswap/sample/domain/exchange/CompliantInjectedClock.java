package com.cryptoswap.sample.domain.exchange;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

public class CompliantInjectedClock {

  private final Clock clock;

  public CompliantInjectedClock(Clock clock) {
    this.clock = clock;
  }

  public Instant expiresAt() {
    return Instant.now(clock).plusSeconds(900);
  }

  public LocalDate today() {
    return LocalDate.now(clock);
  }

  public long nowInMillis() {
    return clock.millis();
  }
}
