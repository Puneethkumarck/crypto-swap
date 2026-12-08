package com.cryptoswap.exchange.domain.unassigneddeposit.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

public record UnassignedDepositReturnRequested(
  UUID publicId,
  String depositAddress,
  String transferId,
  String reference,
  String destinationAddress,
  CryptoAmount amount) implements StateChangedEvent {

  public UnassignedDepositReturnRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(transferId, "transferId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(destinationAddress, "destinationAddress");
    Objects.requireNonNull(amount, "amount");
  }
}
