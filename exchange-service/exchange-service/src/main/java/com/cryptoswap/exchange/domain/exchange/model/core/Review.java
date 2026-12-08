package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public record Review(String idempotencyKey, ReviewOutcome outcome, String reason, Instant decidedAt) {

  public Review {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(outcome, "outcome");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(decidedAt, "decidedAt");
  }

  public static Review decided(ReviewOrder order, Instant at) {
    return new Review(order.idempotencyKey(), order.outcome(), order.reason(), at.truncatedTo(ChronoUnit.MICROS));
  }
}
