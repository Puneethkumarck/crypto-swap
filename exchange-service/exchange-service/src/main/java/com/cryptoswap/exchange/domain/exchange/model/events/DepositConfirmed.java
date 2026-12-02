package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// An Exchange's deposit has the confirmations its Asset needs: the amount received is at custody and owed to the
// Guest, which the Ledger records under the reference (#3, stories 85 and 87). Published as a Posting request.
public record DepositConfirmed(UUID publicId, String reference, CryptoAmount amount) implements StateChangedEvent {

  public DepositConfirmed {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
  }
}
