package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;

public record ReviewOrder(String idempotencyKey, ReviewOutcome outcome, String reason) {

  public ReviewOrder {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(outcome, "outcome");
    Objects.requireNonNull(reason, "reason");
  }
}
