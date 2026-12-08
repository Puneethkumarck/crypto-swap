package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.UUID;

public record OperatorActionResponse(
  UUID id,
  String operator,
  OperatorActionType action,
  SubjectType subjectType,
  String subject,
  String reason,
  Instant actedAt) {
}
