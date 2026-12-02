package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

// A scope paused now: the ordered pair send to receive, or all pairs when both are null, with the
// operator who paused it, why and when.
public record CreationPauseResponse(
  @Nullable Asset send,
  @Nullable Asset receive,
  String pausedBy,
  String reason,
  Instant pausedAt) {
}
