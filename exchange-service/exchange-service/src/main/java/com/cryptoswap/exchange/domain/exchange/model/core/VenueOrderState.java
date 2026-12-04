package com.cryptoswap.exchange.domain.exchange.model.core;

// Where a Venue Order exchange-service asked venue-service for stands: requested and not yet reported, reported
// final (filled in full, in part or not at all), or reported failed with nothing placed.
public enum VenueOrderState {
  REQUESTED, COMPLETED, FAILED
}
