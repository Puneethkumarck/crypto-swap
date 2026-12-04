package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// An Exchange's proceeds less our Margin are to be withdrawn from the Venue to the Recipient Address (ADR-0002, #28),
// under the reference. Published as a withdrawal request to venue-service, whose result comes back under the
// reference (ADR-0024).
public record PayoutRequested(UUID publicId, String reference, CryptoAmount amount, String recipientAddress)
  implements
    StateChangedEvent {

  public PayoutRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(recipientAddress, "recipientAddress");
  }
}
