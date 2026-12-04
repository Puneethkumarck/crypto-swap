package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import java.util.UUID;

// venue-service is to report when the Venue has credited an Exchange's sweep, named by its transaction's hash
// (ADR-0002). Published as a deposit watch request; the credit comes back under the reference (ADR-0024).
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
