package com.cryptoswap.custody.domain.transfer.model.core;

import java.time.Duration;

// How long a send the custody vendor accepted may take to confirm on chain before an operator is
// alerted. The transfer stays in flight either way.
public record ConfirmationDeadline(Duration duration) {

  public ConfirmationDeadline {
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A confirmation deadline must be positive, not " + duration);
    }
  }
}
