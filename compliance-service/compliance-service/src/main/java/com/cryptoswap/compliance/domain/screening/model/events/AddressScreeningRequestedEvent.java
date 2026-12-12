package com.cryptoswap.compliance.domain.screening.model.events;

import com.cryptoswap.compliance.domain.common.model.Asset;
import java.util.Objects;
import java.util.UUID;

public record AddressScreeningRequestedEvent(UUID exchangeId, String reference, Asset asset, String address) {

  public AddressScreeningRequestedEvent {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(asset, "asset");
    Objects.requireNonNull(address, "address");
  }
}
