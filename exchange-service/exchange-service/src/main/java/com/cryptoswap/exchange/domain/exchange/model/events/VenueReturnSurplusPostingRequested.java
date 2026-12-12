package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

public record VenueReturnSurplusPostingRequested(UUID publicId, String reference, CryptoAmount surplus)
  implements
    StateChangedEvent {

  public VenueReturnSurplusPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(surplus, "surplus");
  }
}
