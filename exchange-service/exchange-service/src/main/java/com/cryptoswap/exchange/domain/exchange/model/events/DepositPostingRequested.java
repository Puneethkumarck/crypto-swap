package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// An Exchange's confirmed deposit is to be recorded in the Ledger: the amount received is at custody and owed to the
// Guest, which ledger-service records under the reference (#3, stories 85 and 87). Published as a Posting request.
public record DepositPostingRequested(UUID publicId, String reference, CryptoAmount amount)
  implements
    StateChangedEvent {

  public DepositPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
  }
}
