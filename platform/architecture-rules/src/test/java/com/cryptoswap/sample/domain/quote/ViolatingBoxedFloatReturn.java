package com.cryptoswap.sample.domain.quote;

import java.math.BigDecimal;

public class ViolatingBoxedFloatReturn {

  public Float asFloat(BigDecimal amount) {
    return amount.floatValue();
  }
}
