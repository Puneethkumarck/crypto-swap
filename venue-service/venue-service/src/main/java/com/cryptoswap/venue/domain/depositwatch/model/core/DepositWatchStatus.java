package com.cryptoswap.venue.domain.depositwatch.model.core;

// WATCHING until the Venue credits the deposit; FAILED only after repeated failures specific to the
// watch. A watch has no deadline.
public enum DepositWatchStatus {
  WATCHING, CREDITED, FAILED
}
