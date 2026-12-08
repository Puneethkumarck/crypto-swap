package com.cryptoswap.exchange.infrastructure.workflow;

import java.util.Objects;
import java.util.UUID;

public record ApprovalSignalEntry(UUID exchangeId) {

  public ApprovalSignalEntry {
    Objects.requireNonNull(exchangeId, "exchangeId");
  }
}
