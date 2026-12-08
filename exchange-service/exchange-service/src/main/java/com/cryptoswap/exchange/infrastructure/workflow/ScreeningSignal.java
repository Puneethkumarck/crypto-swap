package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import java.util.Objects;

public record ScreeningSignal(String reference, ScreeningDecision decision) {

  public ScreeningSignal {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(decision, "decision");
  }

  boolean answers(String requested) {
    return reference.equals(requested);
  }
}
