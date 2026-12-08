package com.cryptoswap.exchange.domain.exchange.model.events;

import java.util.Objects;
import java.util.UUID;

public record VenueCredited(UUID exchangeId, String reference) {

  public VenueCredited {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
  }
}
