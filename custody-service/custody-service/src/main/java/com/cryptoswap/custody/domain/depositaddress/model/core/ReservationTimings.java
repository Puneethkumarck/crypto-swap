package com.cryptoswap.custody.domain.depositaddress.model.core;

import java.time.Duration;

// How long a reservation is claimed by the request that made it, and how often a request for the
// same Exchange looks again while it waits. The claim must outlast a call to the custody vendor.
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

  // A request that has waited this long stops: the claim it waited on outlasts any vendor call.
  public Duration longestWait() {
    return claim.multipliedBy(2);
  }
}
