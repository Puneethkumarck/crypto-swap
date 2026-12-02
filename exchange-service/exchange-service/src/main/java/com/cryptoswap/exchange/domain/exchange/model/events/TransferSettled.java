package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.TransferResult;
import java.util.Objects;
import java.util.UUID;

// custody-service settled one of an Exchange's transfer requests, named by its reference (ADR-0014).
public record TransferSettled(UUID exchangeId, String reference, TransferResult result) {

  public TransferSettled {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(result, "result");
  }
}
