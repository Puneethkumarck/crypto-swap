package com.cryptoswap.exchange.infrastructure.workflow;

import java.util.Objects;

// venue-service's report that the Venue credited a deposit the Exchange asked it to watch, as the Exchange Workflow
// receives it in a signal (ADR-0024): the reference of the watch request it answers.
public record CreditSignal(String reference) {

  public CreditSignal {
    Objects.requireNonNull(reference, "reference");
  }

  // Whether this answers the request with the reference.
  boolean answers(String requested) {
    return reference.equals(requested);
  }
}
