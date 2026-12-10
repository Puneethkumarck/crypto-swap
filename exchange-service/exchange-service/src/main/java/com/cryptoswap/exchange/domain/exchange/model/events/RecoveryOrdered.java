package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

public record RecoveryOrdered(UUID publicId) implements StateChangedEvent {

  public RecoveryOrdered {
    Objects.requireNonNull(publicId, "publicId");
  }
}
