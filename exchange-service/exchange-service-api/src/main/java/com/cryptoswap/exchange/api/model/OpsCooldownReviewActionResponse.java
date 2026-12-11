package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record OpsCooldownReviewActionResponse(
  CooldownReviewActionKind kind,
  String reason,
  String operator,
  @Nullable String screeningReference,
  boolean rescreened,
  @Nullable Instant reportMadeAt,
  Instant at) {
}
