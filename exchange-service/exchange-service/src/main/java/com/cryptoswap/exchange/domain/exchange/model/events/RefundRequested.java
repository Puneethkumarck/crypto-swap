package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

public record RefundRequested(UUID publicId, String reference, CryptoAmount amount, String destinationAddress,
  boolean fromHoldingWallet) implements StateChangedEvent {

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
