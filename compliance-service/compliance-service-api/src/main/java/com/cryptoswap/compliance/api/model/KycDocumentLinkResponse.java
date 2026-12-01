package com.cryptoswap.compliance.api.model;

import java.time.Instant;
import java.util.UUID;

// The KYC document link on record under the Exchange and key; a retried request gets the same answer.
public record KycDocumentLinkResponse(
  UUID exchangeId,
  String idempotencyKey,
  String documentReference,
  String operator,
  Instant linkedAt) {
}
