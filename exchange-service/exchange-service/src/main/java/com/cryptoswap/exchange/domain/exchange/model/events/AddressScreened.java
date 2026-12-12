package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import java.util.Objects;
import java.util.UUID;

public record AddressScreened(UUID exchangeId, String reference, ScreeningDecision decision) {

  public AddressScreened {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(decision, "decision");
  }
}
