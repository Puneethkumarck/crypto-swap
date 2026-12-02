package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// What the Exchange Workflow waits for once a deposit screening is requested: the result under this reference, for
// at most the timeout, after which the Exchange stops for an operator (ADR-0024).
public record ScreeningWait(String reference, Duration timeout) {

  public ScreeningWait {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(timeout, "timeout");
  }
}
