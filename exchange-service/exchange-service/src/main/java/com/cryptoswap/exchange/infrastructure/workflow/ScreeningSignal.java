package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import java.util.Objects;

// A deposit screening decision compliance-service published, as the Exchange Workflow receives it in a signal
// (ADR-0024): the reference of the request it answers and the decision.
public record ScreeningSignal(String reference, ScreeningDecision decision) {

  public ScreeningSignal {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(decision, "decision");
  }

  // Whether this answers the request with the reference.
  boolean answers(String requested) {
    return reference.equals(requested);
  }
}
