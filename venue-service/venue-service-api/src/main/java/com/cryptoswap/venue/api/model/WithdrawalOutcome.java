package com.cryptoswap.venue.api.model;

// How a withdrawal ended: COMPLETED once the Venue reports it confirmed on chain; FAILED when the
// Venue refused it, or reports it cancelled, rejected or failed.
public enum WithdrawalOutcome {
  COMPLETED, FAILED
}
