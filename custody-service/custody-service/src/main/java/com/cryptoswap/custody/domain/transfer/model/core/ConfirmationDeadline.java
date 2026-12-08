package com.cryptoswap.custody.domain.transfer.model.core;

import java.time.Duration;

public record ConfirmationDeadline(Duration duration) {

  public ConfirmationDeadline {
    if (!duration.isPositive()) {
      throw new IllegalArgumentException("A confirmation deadline must be positive, not " + duration);
    }
  }
}
