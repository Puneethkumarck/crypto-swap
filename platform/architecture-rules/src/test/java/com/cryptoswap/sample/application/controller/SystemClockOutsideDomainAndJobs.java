package com.cryptoswap.sample.application.controller;

import java.time.Instant;

/** The Clock rule covers the domain and jobs only; this class is in neither. */
public class SystemClockOutsideDomainAndJobs {

  public Instant receivedAt() {
    return Instant.now();
  }
}
