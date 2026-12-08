package com.cryptoswap.exchange.infrastructure.workflow;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record ExchangeWorkflowStart(UUID exchangeId, Instant depositDeadline) {

  public ExchangeWorkflowStart {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(depositDeadline, "depositDeadline");
  }
}
