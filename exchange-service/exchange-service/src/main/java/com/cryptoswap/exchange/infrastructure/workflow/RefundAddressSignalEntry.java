package com.cryptoswap.exchange.infrastructure.workflow;

import java.util.Objects;
import java.util.UUID;

// The outbox record that tells an Exchange's Workflow the Guest gave its Refund Address (#31): written in the
// transaction that records the address, so the signal is sent once that commits, and tried again until it is
// (ADR-0024).
public record RefundAddressSignalEntry(UUID exchangeId) {

  public RefundAddressSignalEntry {
    Objects.requireNonNull(exchangeId, "exchangeId");
  }
}
