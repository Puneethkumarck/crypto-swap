package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

public record ExtraDepositChanged(UUID publicId, String transferId) implements StateChangedEvent {

  public ExtraDepositChanged {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(transferId, "transferId");
  }
}
