package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// An Exchange that cannot complete is to be refunded to its Refund Address (#30): the amount to send, from custody,
// under the reference, the network fee paid on top. Published as a transfer request to custody-service, whose result
// comes back under the reference (ADR-0024).
public record RefundRequested(UUID publicId, String reference, CryptoAmount amount, String destinationAddress)
  implements
    StateChangedEvent {

  public RefundRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(destinationAddress, "destinationAddress");
  }
}
