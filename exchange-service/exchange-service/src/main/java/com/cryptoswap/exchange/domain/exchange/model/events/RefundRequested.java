package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// An Exchange that cannot complete is to be refunded to its Refund Address (#30): the amount to send, from custody,
// or from the holding wallet once an unclaimed deposit was moved there (#34), under the reference, the network fee
// paid on top. Published as a transfer request to custody-service, whose result comes back under the reference
// (ADR-0024).
public record RefundRequested(UUID publicId, String reference, CryptoAmount amount, String destinationAddress,
  boolean fromHoldingWallet) implements StateChangedEvent {

  // A refund from custody, the Deposit Address the deposit arrived at.
  public RefundRequested(UUID publicId, String reference, CryptoAmount amount, String destinationAddress) {
    this(publicId, reference, amount, destinationAddress, false);
  }

  public RefundRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(destinationAddress, "destinationAddress");
  }
}
