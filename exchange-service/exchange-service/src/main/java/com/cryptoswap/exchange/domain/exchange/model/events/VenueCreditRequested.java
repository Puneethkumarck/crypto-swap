package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

public record VenueCreditRequested(UUID publicId, String reference, Asset asset, String transactionHash)
  implements
    StateChangedEvent {

  public VenueCreditRequested {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(asset, "asset");
    Objects.requireNonNull(transactionHash, "transactionHash");
  }
}
