package com.cryptoswap.compliance.api.model;

import java.time.Instant;
import java.util.UUID;

// The review decision on record under the Exchange and key; a retried request gets the same answer.
public record ReviewDecisionResponse(
  UUID exchangeId,
  String idempotencyKey,
  ReviewOutcome outcome,
  String operator,
  Instant decidedAt) {
}
