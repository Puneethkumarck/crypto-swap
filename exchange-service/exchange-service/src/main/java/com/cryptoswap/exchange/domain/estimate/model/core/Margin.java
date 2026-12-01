package com.cryptoswap.exchange.domain.estimate.model.core;

import java.math.BigDecimal;
import java.util.Objects;

// Our earnings on an Exchange, as a fraction of the traded amount: at least 0 and below 1.
public record Margin(BigDecimal rate) {

  public Margin {
    Objects.requireNonNull(rate, "rate");
    if (rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) >= 0) {
      throw new IllegalArgumentException("A Margin is at least 0 and below 1, got " + rate.toPlainString());
    }
  }
}
