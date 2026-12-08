package com.cryptoswap.compliance.api.model;

import java.time.Instant;
import java.util.UUID;

public record KycDocumentLinkResponse(
  UUID exchangeId,
  String idempotencyKey,
  String documentReference,
  String operator,
  Instant linkedAt) {
}
