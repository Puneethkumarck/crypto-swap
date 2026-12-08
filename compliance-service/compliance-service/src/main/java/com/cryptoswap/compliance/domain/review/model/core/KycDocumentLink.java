package com.cryptoswap.compliance.domain.review.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Builder(toBuilder = true, access = PACKAGE)
public record KycDocumentLink(
  UUID id,
  UUID publicId,
  UUID exchangeId,
  String idempotencyKey,
  String documentReference,
  String operator,
  Instant linkedAt) {

  public KycDocumentLink {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(documentReference, "documentReference");
    Objects.requireNonNull(operator, "operator");
    Objects.requireNonNull(linkedAt, "linkedAt");
  }

  public static KycDocumentLink createNew(UUID exchangeId, String idempotencyKey, String documentReference,
    String operator, Instant linkedAt) {
    return KycDocumentLink.builder()
      .id(UuidCreator.getTimeBased())
      .publicId(UuidCreator.getTimeBased())
      .exchangeId(exchangeId)
      .idempotencyKey(idempotencyKey)
      .documentReference(documentReference)
      .operator(operator)
      .linkedAt(linkedAt)
      .build();
  }

  public boolean isSameLink(String requestedDocumentReference, String requestedOperator) {
    return documentReference.equals(requestedDocumentReference) && operator.equals(requestedOperator);
  }
}
