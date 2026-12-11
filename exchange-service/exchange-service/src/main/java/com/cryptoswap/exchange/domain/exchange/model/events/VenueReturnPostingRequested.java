package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

public record VenueReturnPostingRequested(UUID publicId, String reference, CryptoAmount received,
  CryptoAmount networkFee, CryptoAmount leftover) implements StateChangedEvent {

  public VenueReturnPostingRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(received, "received");
    Objects.requireNonNull(networkFee, "networkFee");
    Objects.requireNonNull(leftover, "leftover");
  }
}
