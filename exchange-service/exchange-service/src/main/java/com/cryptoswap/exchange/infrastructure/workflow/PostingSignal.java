package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import java.util.Objects;

// ledger-service's result for a Posting request, as the Exchange Workflow receives it in a signal (ADR-0024): the
// reference of the request it answers and what ledger-service did with it.
public record PostingSignal(String reference, PostingOutcome outcome) {

  public PostingSignal {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(outcome, "outcome");
  }

  // Whether this answers the request with the reference.
  boolean answers(String requested) {
    return reference.equals(requested);
  }
}
