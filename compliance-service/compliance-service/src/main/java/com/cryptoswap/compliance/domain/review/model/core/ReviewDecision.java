package com.cryptoswap.compliance.domain.review.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

@Builder(toBuilder = true, access = PACKAGE)
public record ReviewDecision(
  UUID id,
  UUID publicId,
  UUID exchangeId,
  String idempotencyKey,
  ReviewOutcome outcome,
  String operator,
  Instant decidedAt,
  @Nullable String depositReference) {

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
    @Nullable String depositReference, String operator, Instant decidedAt) {
    return ReviewDecision.builder()
      .id(UuidCreator.getTimeBased())
      .publicId(UuidCreator.getTimeBased())
      .exchangeId(exchangeId)
      .idempotencyKey(idempotencyKey)
      .outcome(outcome)
      .operator(operator)
      .decidedAt(decidedAt)
      .depositReference(depositReference)
      .build();
  }

  public boolean isSameDecision(ReviewOutcome requestedOutcome, @Nullable String requestedDepositReference,
    String requestedOperator) {
    return outcome == requestedOutcome && Objects.equals(depositReference, requestedDepositReference)
      && operator.equals(requestedOperator);
  }
}
