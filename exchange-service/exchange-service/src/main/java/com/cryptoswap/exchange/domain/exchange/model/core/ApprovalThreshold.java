package com.cryptoswap.exchange.domain.exchange.model.core;

import java.math.BigDecimal;
import java.util.Objects;

public record ApprovalThreshold(BigDecimal fraction) {

  public ApprovalThreshold {
    Objects.requireNonNull(fraction, "fraction");
    if (fraction.signum() <= 0 || fraction.compareTo(BigDecimal.ONE) >= 0) {
      throw new IllegalArgumentException(
        "An approval threshold is above 0 and below 1, got " + fraction.toPlainString());
    }
  }
}
