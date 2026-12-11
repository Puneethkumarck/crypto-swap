package com.cryptoswap.exchange.infrastructure.workflow;

import java.util.Objects;
import java.util.UUID;

public record ExtraDepositSignalEntry(UUID exchangeId, String transferId) {

  public ExtraDepositSignalEntry {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(transferId, "transferId");
  }
}
