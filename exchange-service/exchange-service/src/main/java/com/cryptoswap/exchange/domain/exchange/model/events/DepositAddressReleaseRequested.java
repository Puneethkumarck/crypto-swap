package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// The Exchange's cooldown ended with no other transfer on its Deposit Address, so custody-service is asked to return
// the address to the pool (#33). The request asks for no result (ADR-0029).
public record DepositAddressReleaseRequested(UUID publicId) implements StateChangedEvent {

  public DepositAddressReleaseRequested {
    Objects.requireNonNull(publicId, "publicId");
  }
}
