package com.cryptoswap.venue.domain.withdrawal.model.core;

public record WithdrawalLimits(int maxFailedChecks, int withdrawalsPerPoll) {

  public WithdrawalLimits {
    if (maxFailedChecks < 1 || withdrawalsPerPoll < 1) {
      throw new IllegalArgumentException("Limits must be positive, got maxFailedChecks=%d withdrawalsPerPoll=%d"
        .formatted(maxFailedChecks, withdrawalsPerPoll));
    }
  }
}
