package com.cryptoswap.exchange.domain.exchange.model.core;

// How venue-service reports a Venue Order ended: final on the Venue, or failed with nothing placed.
public enum VenueOrderOutcome {
  COMPLETED, FAILED
}
