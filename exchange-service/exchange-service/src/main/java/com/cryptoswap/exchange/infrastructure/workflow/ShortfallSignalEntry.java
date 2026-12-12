package com.cryptoswap.exchange.infrastructure.workflow;

import java.util.Objects;
import java.util.UUID;

public record ShortfallSignalEntry(UUID exchangeId, String origin, boolean posted) {

  public ShortfallSignalEntry {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(origin, "origin");
  }
}
