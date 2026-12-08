package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record StageHistoryResponse(
  ExchangeStage stage,
  Instant changedAt,
  String changedBy,
  @Nullable String reason) {
}
