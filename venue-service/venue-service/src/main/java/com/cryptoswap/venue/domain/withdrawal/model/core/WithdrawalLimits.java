package com.cryptoswap.venue.domain.withdrawal.model.core;

// How many failures specific to a withdrawal the confirmation poll counts before it parks it, and
// how many withdrawals one poll asks the Venue about.
public record WithdrawalLimits(int maxFailedChecks, int withdrawalsPerPoll) {

  public WithdrawalLimits {
    if (maxFailedChecks < 1 || withdrawalsPerPoll < 1) {
      throw new IllegalArgumentException("Limits must be positive, got maxFailedChecks=%d withdrawalsPerPoll=%d"
        .formatted(maxFailedChecks, withdrawalsPerPoll));
    }
  }
}
