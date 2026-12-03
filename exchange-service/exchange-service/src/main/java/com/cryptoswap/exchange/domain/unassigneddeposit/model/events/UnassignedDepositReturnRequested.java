package com.cryptoswap.exchange.domain.unassigneddeposit.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// An operator asked for an unassigned deposit to be returned: custody-service is to send the amount to the
// destination, naming the deposit by the vendor's transfer ID and its Deposit Address, under the reference.
// Published as a RETURN_DEPOSIT transfer request with no Exchange, keyed by the Deposit Address (ADR-0014).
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
