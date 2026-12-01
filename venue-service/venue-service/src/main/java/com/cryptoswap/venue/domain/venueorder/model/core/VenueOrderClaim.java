package com.cryptoswap.venue.domain.venueorder.model.core;

import java.time.Duration;

// How long a delivery holds a Venue Order while it asks the Venue about it (ADR-0022). It must
// outlast every Venue call one delivery makes between two claims, so a claim ends only when the
// delivery that took it died.
public record VenueOrderClaim(Duration duration) {

  public VenueOrderClaim {
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A Venue Order claim must be positive, not " + duration);
    }
  }
}
