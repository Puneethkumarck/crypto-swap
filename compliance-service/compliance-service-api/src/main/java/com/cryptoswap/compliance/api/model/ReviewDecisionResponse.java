package com.cryptoswap.compliance.api.model;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ReviewDecisionResponse(
  UUID exchangeId,
  String idempotencyKey,
  ReviewOutcome outcome,
  String operator,
  Instant decidedAt,
  @Nullable String depositReference) {

  public ReviewDecisionResponse(UUID exchangeId, String idempotencyKey, ReviewOutcome outcome, String operator,
    Instant decidedAt) {
    this(exchangeId, idempotencyKey, outcome, operator, decidedAt, null);
  }
}
