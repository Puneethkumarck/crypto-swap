package com.cryptoswap.custody.domain.transfer.model.core;

import java.time.Duration;

// How long a delivery holds a transfer while it asks the custody vendor about it. It must outlast
// every vendor call one delivery makes, so a claim ends only when the delivery that took it died.
public record TransferClaim(Duration duration) {

  public TransferClaim {
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A transfer claim must be positive, not " + duration);
    }
  }
}
