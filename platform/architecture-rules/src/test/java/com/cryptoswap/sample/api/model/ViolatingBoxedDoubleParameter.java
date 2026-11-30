package com.cryptoswap.sample.api.model;

import java.math.BigDecimal;

public class ViolatingBoxedDoubleParameter {

  public BigDecimal scale(BigDecimal amount, Double factor) {
    return amount.multiply(BigDecimal.valueOf(factor));
  }
}
