package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

// An Exchange was recorded in Waiting; its Workflow is to start, with the expiry timer running to the
// deposit deadline (ADR-0024).
public record ExchangeCreated(UUID publicId, Instant depositDeadline) implements StateChangedEvent {

  public ExchangeCreated {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(depositDeadline, "depositDeadline");
  }
}
