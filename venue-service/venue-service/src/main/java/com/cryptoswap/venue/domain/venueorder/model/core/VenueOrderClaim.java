package com.cryptoswap.venue.domain.venueorder.model.core;

import java.time.Duration;

public record VenueOrderClaim(Duration duration) {

  public VenueOrderClaim {
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A Venue Order claim must be positive, not " + duration);
    }
  }
}
