package com.cryptoswap.custody.api.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record DepositDroppedNotification(
  @Nullable UUID exchangeId,
  String depositAddress,
  String transferId,
  String transactionHash,
  AssetCode asset,
  BigDecimal amount,
  Instant droppedAt) {
}
