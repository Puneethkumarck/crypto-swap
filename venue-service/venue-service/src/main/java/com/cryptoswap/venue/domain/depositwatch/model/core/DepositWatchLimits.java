package com.cryptoswap.venue.domain.depositwatch.model.core;

// How many failures specific to a watch it may have before it is marked failed, and how many open
// watches one poll asks the Venue about.
public record DepositWatchLimits(int maxFailedChecks, int watchesPerPoll) {

  public DepositWatchLimits {
    if (maxFailedChecks < 1 || watchesPerPoll < 1) {
      throw new IllegalArgumentException(
        "Limits must be positive, got maxFailedChecks=%d watchesPerPoll=%d".formatted(maxFailedChecks, watchesPerPoll));
    }
  }
}
