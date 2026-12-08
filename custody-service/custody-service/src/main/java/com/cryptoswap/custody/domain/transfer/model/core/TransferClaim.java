package com.cryptoswap.custody.domain.transfer.model.core;

import java.time.Duration;

public record TransferClaim(Duration duration) {

  public TransferClaim {
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A transfer claim must be positive, not " + duration);
    }
  }
}
