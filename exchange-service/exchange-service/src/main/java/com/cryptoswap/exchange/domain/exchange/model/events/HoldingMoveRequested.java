package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// An unclaimed deposit is to be moved from its Deposit Address to the holding wallet (#34, ADR-0004): the amount to
// move under the reference, the network fee paid on top. Published as a transfer request to custody-service, whose
// result comes back under the reference (ADR-0024).
public record HoldingMoveRequested(UUID publicId, String reference, CryptoAmount amount) implements StateChangedEvent {

  public HoldingMoveRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
  }
}
