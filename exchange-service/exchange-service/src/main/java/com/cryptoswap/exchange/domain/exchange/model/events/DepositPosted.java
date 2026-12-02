package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import java.util.Objects;
import java.util.UUID;

// ledger-service processed an Exchange's Posting request, named by its reference (ADR-0014).
public record DepositPosted(UUID exchangeId, String reference, PostingOutcome outcome) {

  public DepositPosted {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(outcome, "outcome");
  }
}
