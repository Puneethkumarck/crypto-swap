package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.RecoveryAction;
import org.jspecify.annotations.Nullable;

public record OperatorRecoveryJson(
  String idempotencyKey,
  RecoveryAction action,
  String reason,
  Exchange.Stage stage,
  String orderedAt,
  @Nullable String carriedOutAt) {
}
