package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Duration;
import java.util.Objects;

public record ResultWait(String reference, Duration timeout) {

  public ResultWait {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(timeout, "timeout");
  }
}
