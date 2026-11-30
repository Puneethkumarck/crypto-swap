package com.cryptoswap.sample.domain.quote;

import java.math.BigDecimal;

public class ViolatingPrimitiveFloatParameter {

  public BigDecimal scale(BigDecimal amount, float factor) {
    return amount.multiply(BigDecimal.valueOf(factor));
  }
}
