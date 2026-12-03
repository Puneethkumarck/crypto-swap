package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

// One entry of an Exchange's Stage history: the Stage it moved to, when, by whom (SYSTEM for the service itself)
// and why.
public record StageHistoryResponse(
  ExchangeStage stage,
  Instant changedAt,
  String changedBy,
  @Nullable String reason) {
}
