package com.cryptoswap.sample.infrastructure.db;

import java.math.BigDecimal;

public class ViolatingPrimitiveDoubleReturn {

  public double asDouble(BigDecimal amount) {
    return amount.doubleValue();
  }
}
