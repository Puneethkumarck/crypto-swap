package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

public record ApprovalAnswered(UUID publicId) implements StateChangedEvent {

  public ApprovalAnswered {
    Objects.requireNonNull(publicId, "publicId");
  }
}
