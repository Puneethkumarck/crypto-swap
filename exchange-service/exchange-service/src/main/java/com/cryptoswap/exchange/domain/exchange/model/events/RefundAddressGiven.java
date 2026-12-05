package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// The Guest gave the Refund Address an Exchange in Refund Pending waited for (#31). Its Workflow is told through the
// outbox, so a committed address always reaches it (ADR-0024); the address itself stays on the Exchange.
public record RefundAddressGiven(UUID publicId) implements StateChangedEvent {

  public RefundAddressGiven {
    Objects.requireNonNull(publicId, "publicId");
  }
}
