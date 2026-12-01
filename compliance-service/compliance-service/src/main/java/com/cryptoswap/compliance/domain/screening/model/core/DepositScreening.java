package com.cryptoswap.compliance.domain.screening.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

// An entry of the compliance record for one deposit screening request, under the request's idempotent reference.
// It is append-only: it has no lifecycle, so no state machine, status history or ChangeResult.
@Builder(toBuilder = true, access = PACKAGE)
public record DepositScreening(
  UUID id,
  UUID publicId,
  UUID exchangeId,
  String reference,
  DepositTransaction transaction,
  ScreeningResult result,
  Decision decision,
  Instant screenedAt) {

  public DepositScreening {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(transaction, "transaction");
    Objects.requireNonNull(result, "result");
    Objects.requireNonNull(decision, "decision");
    Objects.requireNonNull(screenedAt, "screenedAt");
  }

  // A new entry of the compliance record, with time-based ids of its own.
  public static DepositScreening createNew(UUID exchangeId, String reference, DepositTransaction transaction,
    ScreeningResult result, Decision decision, Instant screenedAt) {
    return DepositScreening.builder()
      .id(UuidCreator.getTimeBased())
      .publicId(UuidCreator.getTimeBased())
      .exchangeId(exchangeId)
      .reference(reference)
      .transaction(transaction)
      .result(result)
      .decision(decision)
      .screenedAt(screenedAt)
      .build();
  }
}
