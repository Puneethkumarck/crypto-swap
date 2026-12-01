package com.cryptoswap.venue.api.model;

// How a Venue Order ended: COMPLETED once the Venue reports it final, filled in full, in part or not
// at all; FAILED when the Venue placed nothing.
public enum VenueOrderOutcome {
  COMPLETED, FAILED
}
