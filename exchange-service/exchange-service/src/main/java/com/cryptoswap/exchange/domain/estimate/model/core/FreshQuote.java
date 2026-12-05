package com.cryptoswap.exchange.domain.estimate.model.core;

import java.util.Objects;
import org.jspecify.annotations.Nullable;

// What one read of the Venue's terms gives for an amount already received (#32): the pair's limits and, when the
// amount is within them, the Estimate for sending it. Outside the limits there is no Estimate.
public record FreshQuote(Limits limits, @Nullable Estimate estimate) {

  public FreshQuote {
    Objects.requireNonNull(limits, "limits");
  }
}
