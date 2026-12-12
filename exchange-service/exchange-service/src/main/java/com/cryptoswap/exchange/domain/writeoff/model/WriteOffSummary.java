package com.cryptoswap.exchange.domain.writeoff.model;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.ledger.PostingEntry;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record WriteOffSummary(
  UUID publicId,
  @Nullable UUID exchangeId,
  @Nullable String depositAddress,
  CryptoAmount amount,
  String reason,
  String origin,
  List<PostingEntry> entries,
  WriteOff.Status status,
  @Nullable String postingReference,
  Instant createdAt,
  Instant statusChangedAt) {

  public WriteOffSummary {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(origin, "origin");
    entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(statusChangedAt, "statusChangedAt");
  }
}
