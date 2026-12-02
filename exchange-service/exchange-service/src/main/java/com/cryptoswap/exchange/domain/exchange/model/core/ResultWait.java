package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

// What the Exchange Workflow waits for once it has asked another service to act: the result under this reference,
// for at most the timeout, after which the Exchange stops for an operator (ADR-0024).
public record ResultWait(String reference, Duration timeout) {

  public ResultWait {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(timeout, "timeout");
  }
}
