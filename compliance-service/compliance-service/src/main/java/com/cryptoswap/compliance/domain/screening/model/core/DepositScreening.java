package com.cryptoswap.compliance.domain.screening.model.core;

import static lombok.AccessLevel.PACKAGE;

import com.github.f4b6a3.uuid.UuidCreator;
import lombok.Builder;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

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
