package com.cryptoswap.exchange.domain.exchange.model.core;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

public record Review(String idempotencyKey, ReviewOutcome outcome, Instant decidedAt) {

  public Review {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(outcome, "outcome");
    Objects.requireNonNull(decidedAt, "decidedAt");
  }

  public static Review decided(ReviewOrder order, Instant at) {
    return new Review(order.idempotencyKey(), order.outcome(), at.truncatedTo(ChronoUnit.MICROS));
  }
}
