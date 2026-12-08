package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderResult;
import java.util.Objects;
import java.util.UUID;

public record VenueOrderSettled(UUID exchangeId, String reference, VenueOrderResult result) {

  public VenueOrderSettled {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(result, "result");
  }
}
