package com.cryptoswap.exchange.infrastructure.workflow;

import java.util.Objects;
import java.util.UUID;

public record RefundAddressSignalEntry(UUID exchangeId) {

  public RefundAddressSignalEntry {
    Objects.requireNonNull(exchangeId, "exchangeId");
  }
}
