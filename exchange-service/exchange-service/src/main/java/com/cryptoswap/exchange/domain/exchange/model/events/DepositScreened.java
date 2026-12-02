package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import java.util.Objects;
import java.util.UUID;

// compliance-service decided on an Exchange's deposit screening request, named by its reference (ADR-0014).
public record DepositScreened(UUID exchangeId, String reference, ScreeningDecision decision) {

  public DepositScreened {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(decision, "decision");
  }
}
