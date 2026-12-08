package com.cryptoswap.exchange.infrastructure.db.unassigneddeposit;

import com.cryptoswap.exchange.domain.common.model.Asset;
import org.jspecify.annotations.Nullable;

public record DepositReturnJson(
  int attempt,
  String idempotencyKey,
  String destinationAddress,
  String reason,
  String requestedBy,
  String amount,
  String withheld,
  Asset asset,
  @Nullable String transactionHash,
  @Nullable String networkFee,
  @Nullable Asset networkFeeAsset,
  @Nullable String failureReason) {
}
