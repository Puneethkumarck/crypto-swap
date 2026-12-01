package com.cryptoswap.compliance.domain.screening.model.events;

import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import java.util.Objects;
import java.util.UUID;

// The decision on a deposit screening request, published once per reference.
public record DepositScreened(UUID exchangeId, String reference, Decision decision) {

  public DepositScreened {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(decision, "decision");
  }
}
