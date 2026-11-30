package com.cryptoswap.sample.domain.quote;

import java.math.BigDecimal;
import java.util.List;

public record CompliantDecimalOnly(BigDecimal rate, List<BigDecimal> history, long sequence) {

  public BigDecimal apply(BigDecimal amount) {
    return amount.multiply(rate);
  }
}
