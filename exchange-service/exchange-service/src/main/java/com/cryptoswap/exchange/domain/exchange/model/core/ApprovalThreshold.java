package com.cryptoswap.exchange.domain.exchange.model.core;

import java.math.BigDecimal;
import java.util.Objects;

// How much worse than the original Estimate a fresh Estimate before the sweep may be before the Exchange waits for the
// Guest's answer in Awaiting Approval (ADR-0003, #32), as a fraction: 0.02 is 2%. It is configuration (#3, story 77).
public record ApprovalThreshold(BigDecimal fraction) {

  public ApprovalThreshold {
    Objects.requireNonNull(fraction, "fraction");
    if (fraction.signum() <= 0 || fraction.compareTo(BigDecimal.ONE) >= 0) {
      throw new IllegalArgumentException(
        "An approval threshold is above 0 and below 1, got " + fraction.toPlainString());
    }
  }
}
