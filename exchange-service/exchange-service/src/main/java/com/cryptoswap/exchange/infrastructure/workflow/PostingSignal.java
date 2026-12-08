package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import java.util.Objects;

public record PostingSignal(String reference, PostingOutcome outcome) {

  public PostingSignal {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(outcome, "outcome");
  }

  boolean answers(String requested) {
    return reference.equals(requested);
  }
}
