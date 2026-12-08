package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record ExchangeStatusChanged(UUID publicId, Exchange.Status status, Instant changedAt)
  implements
    StateChangedEvent {

  public ExchangeStatusChanged {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(changedAt, "changedAt");
  }
}
