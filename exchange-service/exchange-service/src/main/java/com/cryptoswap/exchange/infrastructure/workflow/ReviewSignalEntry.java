package com.cryptoswap.exchange.infrastructure.workflow;

import java.util.Objects;
import java.util.UUID;

public record ReviewSignalEntry(UUID exchangeId) {

  public ReviewSignalEntry {
    Objects.requireNonNull(exchangeId, "exchangeId");
  }
}
