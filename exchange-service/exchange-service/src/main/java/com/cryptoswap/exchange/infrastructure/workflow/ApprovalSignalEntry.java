package com.cryptoswap.exchange.infrastructure.workflow;

import java.util.Objects;
import java.util.UUID;

// The outbox record that tells an Exchange's Workflow the Guest answered its new Estimate (#32): written in the
// transaction that records the answer, so the signal is sent once that commits, and tried again until it is
// (ADR-0024).
public record ApprovalSignalEntry(UUID exchangeId) {

  public ApprovalSignalEntry {
    Objects.requireNonNull(exchangeId, "exchangeId");
  }
}
