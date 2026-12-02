package com.cryptoswap.venue.domain.withdrawal.model.core;

import java.time.Duration;

// How long a delivery holds a withdrawal while it asks the Venue about it (ADR-0022). It must
// outlast every Venue call one delivery makes between two claims, so a claim ends only when the
// delivery that took it died, or when it was kept after a send whose outcome is unknown.
public record WithdrawalClaim(Duration duration) {

  public WithdrawalClaim {
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A withdrawal claim must be positive, not " + duration);
    }
  }
}
