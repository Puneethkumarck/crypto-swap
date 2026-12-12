package com.cryptoswap.exchange.domain.writeoff.model.events;

import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

public record ShortfallWriteOffSettled(UUID publicId, UUID exchangeId, String origin,
  boolean posted) implements StateChangedEvent {

  public ShortfallWriteOffSettled {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(origin, "origin");
  }
}
