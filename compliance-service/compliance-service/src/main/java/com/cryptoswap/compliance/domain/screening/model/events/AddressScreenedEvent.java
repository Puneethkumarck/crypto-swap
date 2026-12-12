package com.cryptoswap.compliance.domain.screening.model.events;

import com.cryptoswap.compliance.domain.screening.model.core.Decision;
import java.util.Objects;
import java.util.UUID;

public record AddressScreenedEvent(UUID exchangeId, String reference, Decision decision) {

  public AddressScreenedEvent {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(decision, "decision");
  }
}
