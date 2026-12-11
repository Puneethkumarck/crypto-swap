package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.CooldownReviewAction;
import org.jspecify.annotations.Nullable;

public record CooldownReviewActionJson(
  CooldownReviewAction.Kind kind,
  String idempotencyKey,
  String reason,
  String operator,
  @Nullable String screeningReference,
  boolean rescreened,
  @Nullable String reportMadeAt,
  String at) {
}
