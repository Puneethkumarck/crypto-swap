package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record WriteOffResponse(
  UUID id,
  @Nullable UUID exchangeId,
  @Nullable String depositAddress,
  CryptoAmountResponse amount,
  String reason,
  String origin,
  List<OpsPostingEntryResponse> entries,
  WriteOffStatus status,
  @Nullable String postingReference,
  Instant createdAt,
  Instant statusChangedAt) {
}
