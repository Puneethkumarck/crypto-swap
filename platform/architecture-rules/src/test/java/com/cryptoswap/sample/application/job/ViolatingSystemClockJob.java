package com.cryptoswap.sample.application.job;

import java.time.Clock;
import java.time.Instant;

public class ViolatingSystemClockJob {

  private final Clock clock = Clock.systemUTC();

  public Instant startedAt() {
    return clock.instant();
  }
}
