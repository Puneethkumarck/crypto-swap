package com.cryptoswap.compliance.domain.screening.model.events;

import com.cryptoswap.compliance.domain.screening.model.core.DepositTransaction;
import java.util.Objects;
import java.util.UUID;

// exchange-service asks for a deposit to be screened, once per idempotent reference.
public record DepositScreeningRequestedEvent(UUID exchangeId, String reference, DepositTransaction transaction) {

  public DepositScreeningRequestedEvent {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(transaction, "transaction");
  }
}
