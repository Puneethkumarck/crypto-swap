package com.cryptoswap.exchange.infrastructure.workflow;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

// What the Exchange Workflow starts from: the Exchange, and the deadline its expiry timer runs to.
// It is also the outbox record that asks for the start (ADR-0024).
public record ExchangeWorkflowStart(UUID exchangeId, Instant depositDeadline) {

  public ExchangeWorkflowStart {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(depositDeadline, "depositDeadline");
  }
}
