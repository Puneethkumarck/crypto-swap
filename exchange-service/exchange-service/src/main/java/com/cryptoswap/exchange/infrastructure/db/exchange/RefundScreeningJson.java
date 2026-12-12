package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.RefundScreeningState;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import org.jspecify.annotations.Nullable;

public record RefundScreeningJson(
  int number,
  String reference,
  String address,
  RefundScreeningState state,
  @Nullable ScreeningDecision decision) {
}
