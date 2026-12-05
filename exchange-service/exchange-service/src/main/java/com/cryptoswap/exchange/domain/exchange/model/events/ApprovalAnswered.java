package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// The Guest answered the new Estimate of an Exchange in Awaiting Approval (#32). Its Workflow is told through the
// outbox, so a committed answer always reaches it (ADR-0024); the answer itself stays on the Exchange.
public record ApprovalAnswered(UUID publicId) implements StateChangedEvent {

  public ApprovalAnswered {
    Objects.requireNonNull(publicId, "publicId");
  }
}
