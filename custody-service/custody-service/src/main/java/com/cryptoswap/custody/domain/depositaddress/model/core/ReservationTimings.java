package com.cryptoswap.custody.domain.depositaddress.model.core;

import java.time.Duration;

public record ReservationTimings(Duration claim, Duration pollInterval) {

  public ReservationTimings {
    if (!claim.isPositive() || !pollInterval.isPositive()) {
      throw new IllegalArgumentException(
        "Reservation timings must be positive: claim %s, poll interval %s".formatted(claim, pollInterval));
    }
    if (pollInterval.compareTo(claim) >= 0) {
      throw new IllegalArgumentException(
        "The poll interval %s must be shorter than the claim %s".formatted(pollInterval, claim));
    }
  }

  public Duration longestWait() {
    return claim.multipliedBy(2);
  }
}
