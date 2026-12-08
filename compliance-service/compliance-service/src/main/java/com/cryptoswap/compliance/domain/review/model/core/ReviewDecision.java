package com.cryptoswap.compliance.domain.review.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Builder(toBuilder = true, access = PACKAGE)
public record ReviewDecision(
  UUID id,
  UUID publicId,
  UUID exchangeId,
  String idempotencyKey,
  ReviewOutcome outcome,
  String operator,
  Instant decidedAt) {

  public ReviewDecision {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(outcome, "outcome");
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(decidedAt, "decidedAt");
  }

  public static ReviewDecision createNew(UUID exchangeId, String idempotencyKey, ReviewOutcome outcome,
    String operator, Instant decidedAt) {
    return ReviewDecision.builder()
      .id(UuidCreator.getTimeBased())
      .publicId(UuidCreator.getTimeBased())
      .exchangeId(exchangeId)
      .idempotencyKey(idempotencyKey)
      .outcome(outcome)
      .operator(operator)
      .decidedAt(decidedAt)
      .build();
  }

  public boolean isSameDecision(ReviewOutcome requestedOutcome, String requestedOperator) {
    return outcome == requestedOutcome && operator.equals(requestedOperator);
  }
}
