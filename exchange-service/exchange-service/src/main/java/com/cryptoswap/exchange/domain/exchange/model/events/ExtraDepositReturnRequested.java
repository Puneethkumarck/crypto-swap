package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

public record ExtraDepositReturnRequested(
  UUID publicId,
  String reference,
  String transferId,
  String depositAddress,
  String destinationAddress,
  CryptoAmount amount) implements StateChangedEvent {

  public ExtraDepositReturnRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(transferId, "transferId");
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(destinationAddress, "destinationAddress");
    Objects.requireNonNull(amount, "amount");
  }
}
