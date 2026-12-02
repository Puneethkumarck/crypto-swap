package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// An Exchange's screened deposit is to be swept from custody to the Venue's funding address (ADR-0002): the amount
// received, sent to that address under the reference. Published as a transfer request to custody-service, whose
// result comes back under the reference (ADR-0024).
public record SweepRequested(UUID publicId, String reference, CryptoAmount amount, String destinationAddress)
  implements
    StateChangedEvent {

  public SweepRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(destinationAddress, "destinationAddress");
  }
}
