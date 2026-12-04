package com.cryptoswap.ledger.domain.posting.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// The record of a Posting request the Ledger refused, so that a redelivery is recognised and reported once.
@Builder(toBuilder = true, access = PACKAGE)
public record PostingRefusal(
  UUID id,
  @Nullable UUID exchangeId,
  @Nullable String depositAddress,
  String reference,
  String fingerprint,
  RefusalReason reason,
  Instant refusedAt) {

  public PostingRefusal {
    Objects.requireNonNull(id, "id");
    if (exchangeId == null && depositAddress == null) {
      throw new IllegalArgumentException("A refusal names an Exchange or a Deposit Address");
    }
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(fingerprint, "fingerprint");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(refusedAt, "refusedAt");
  }

  public static PostingRefusal createNew(PostingRequest request, RefusalReason reason, Instant refusedAt) {
    return PostingRefusal.builder()
      .id(UuidCreator.getTimeOrderedEpoch())
      .exchangeId(request.exchangeId())
      .depositAddress(request.depositAddress())
      .reference(request.reference())
      .fingerprint(request.fingerprint())
      .reason(reason)
      .refusedAt(refusedAt)
      .build();
  }
}
