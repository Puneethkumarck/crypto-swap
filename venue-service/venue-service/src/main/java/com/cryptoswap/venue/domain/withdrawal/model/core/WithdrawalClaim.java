package com.cryptoswap.venue.domain.withdrawal.model.core;

import java.time.Duration;

public record WithdrawalClaim(Duration duration) {

  public WithdrawalClaim {
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A withdrawal claim must be positive, not " + duration);
    }
  }
}
