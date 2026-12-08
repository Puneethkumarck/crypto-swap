package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.PayoutResult;
import java.util.Objects;
import java.util.UUID;

public record PayoutSettled(UUID exchangeId, String reference, PayoutResult result) {

  public PayoutSettled {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(result, "result");
  }
}
