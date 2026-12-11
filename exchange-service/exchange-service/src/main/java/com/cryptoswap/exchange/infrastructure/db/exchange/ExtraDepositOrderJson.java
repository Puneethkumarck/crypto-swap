package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrderKind;
import org.jspecify.annotations.Nullable;

public record ExtraDepositOrderJson(
  ExtraDepositOrderKind kind,
  String idempotencyKey,
  @Nullable String destinationAddress,
  String reason,
  String operator,
  @Nullable String feeEstimate,
  @Nullable Asset feeEstimateAsset,
  String orderedAt,
  boolean carriedOut) {
}
