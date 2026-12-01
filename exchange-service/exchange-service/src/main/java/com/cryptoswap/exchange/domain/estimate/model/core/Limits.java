package com.cryptoswap.exchange.domain.estimate.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;

// The smallest and largest amount a Guest may send for a pair, in the send Asset.
public record Limits(CryptoAmount minimum, CryptoAmount maximum) {

  public Limits {
    Objects.requireNonNull(minimum, "minimum");
    Objects.requireNonNull(maximum, "maximum");
  }
}
