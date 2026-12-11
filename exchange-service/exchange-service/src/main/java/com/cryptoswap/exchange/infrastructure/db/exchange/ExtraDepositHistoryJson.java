package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import org.jspecify.annotations.Nullable;

public record ExtraDepositHistoryJson(ExtraDeposit.Status status, String changedAt, String changedBy,
  @Nullable String reason) {
}
