package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

public record DepositScreeningRequested(
  UUID publicId,
  String reference,
  String depositAddress,
  String transactionHash,
  CryptoAmount amount) implements StateChangedEvent {

  public DepositScreeningRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(transactionHash, "transactionHash");
    Objects.requireNonNull(amount, "amount");
  }
}
