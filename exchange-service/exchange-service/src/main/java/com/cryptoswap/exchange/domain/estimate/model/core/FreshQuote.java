package com.cryptoswap.exchange.domain.estimate.model.core;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record FreshQuote(Limits limits, @Nullable Estimate estimate) {

  public FreshQuote {
    Objects.requireNonNull(limits, "limits");
  }
}
