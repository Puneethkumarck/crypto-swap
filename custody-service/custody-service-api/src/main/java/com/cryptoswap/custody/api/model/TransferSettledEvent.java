package com.cryptoswap.custody.api.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record TransferSettledEvent(
  UUID transferId,
  String idempotencyReference,
  TransferPurpose purpose,
  @Nullable UUID exchangeId,
  AssetCode asset,
  BigDecimal amount,
  @Nullable String destinationAddress,
  @Nullable String depositTransferId,
  @Nullable String depositAddress,
  TransferOutcome outcome,
  @Nullable String vendorTransferId,
  @Nullable String transactionHash,
  @Nullable BigDecimal networkFee,
  @Nullable AssetCode networkFeeAsset,
  @Nullable String failureReason,
  Instant settledAt) {
}
