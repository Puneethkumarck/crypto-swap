package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.UUID;

// One action an operator took, against its subject: for CREATION, the subject is ALL or a pair such as
// BTC-ETH.
public record OperatorActionResponse(
  UUID id,
  String operator,
  OperatorActionType action,
  SubjectType subjectType,
  String subject,
  String reason,
  Instant actedAt) {
}
