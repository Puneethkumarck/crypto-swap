package com.cryptoswap.venue.domain.depositwatch.model.core;

public record DepositWatchLimits(int maxFailedChecks, int watchesPerPoll) {

  public DepositWatchLimits {
    if (maxFailedChecks < 1 || watchesPerPoll < 1) {
      throw new IllegalArgumentException(
        "Limits must be positive, got maxFailedChecks=%d watchesPerPoll=%d".formatted(maxFailedChecks, watchesPerPoll));
    }
  }
}
