package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record CreationPauseResponse(
  @Nullable Asset send,
  @Nullable Asset receive,
  String pausedBy,
  String reason,
  Instant pausedAt) {
}
