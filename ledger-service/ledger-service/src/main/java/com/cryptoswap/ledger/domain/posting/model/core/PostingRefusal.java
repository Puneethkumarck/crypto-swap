package com.cryptoswap.ledger.domain.posting.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

// The record of a Posting request the Ledger refused, so that a redelivery is recognised and reported once.
@Builder(toBuilder = true, access = PACKAGE)
public record PostingRefusal(
  UUID id,
  UUID exchangeId,
  String reference,
  String fingerprint,
  RefusalReason reason,
  Instant refusedAt) {

  public PostingRefusal {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(fingerprint, "fingerprint");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(refusedAt, "refusedAt");
  }

  public static PostingRefusal createNew(PostingRequest request, RefusalReason reason, Instant refusedAt) {
    return PostingRefusal.builder()
      .id(UuidCreator.getTimeOrderedEpoch())
      .exchangeId(request.exchangeId())
      .reference(request.reference())
      .fingerprint(request.fingerprint())
      .reason(reason)
      .refusedAt(refusedAt)
      .build();
  }
}
