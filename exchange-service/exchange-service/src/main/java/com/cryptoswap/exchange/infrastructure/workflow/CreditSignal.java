package com.cryptoswap.exchange.infrastructure.workflow;

import java.util.Objects;

public record CreditSignal(String reference) {

  public CreditSignal {
    Objects.requireNonNull(reference, "reference");
  }

  boolean answers(String requested) {
    return reference.equals(requested);
  }
}
