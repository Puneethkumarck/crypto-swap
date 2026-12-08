package com.cryptoswap.compliance.api.model;

import java.time.Instant;
import java.util.UUID;

public record ReviewDecisionResponse(
  UUID exchangeId,
  String idempotencyKey,
  ReviewOutcome outcome,
  String operator,
  Instant decidedAt) {
}
