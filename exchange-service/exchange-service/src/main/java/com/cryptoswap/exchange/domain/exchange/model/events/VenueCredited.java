package com.cryptoswap.exchange.domain.exchange.model.events;

import java.util.Objects;
import java.util.UUID;

// venue-service reported that the Venue credited the deposit an Exchange's watch request named, by its reference
// (ADR-0014).
public record VenueCredited(UUID exchangeId, String reference) {

  public VenueCredited {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
  }
}
