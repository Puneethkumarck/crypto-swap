package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// One of an Exchange's Venue Orders is to be placed (ADR-0002): the amount of the Asset sent, sold for the Asset to
// receive at the market price. Published as a request to venue-service, whose result comes back under the reference
// (ADR-0024).
public record VenueOrderRequested(UUID publicId, String reference, CryptoAmount amount, Asset receiveAsset)
  implements
    StateChangedEvent {

  public VenueOrderRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(receiveAsset, "receiveAsset");
  }
}
