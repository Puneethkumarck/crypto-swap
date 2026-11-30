package com.cryptoswap.sample.application.controller;

import java.time.Instant;

public class SystemClockOutsideDomainAndJobs {

  public Instant receivedAt() {
    return Instant.now();
  }
}
