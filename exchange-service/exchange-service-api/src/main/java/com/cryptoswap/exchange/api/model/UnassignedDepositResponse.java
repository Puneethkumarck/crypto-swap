package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record UnassignedDepositResponse(
  UUID id,
  String transferId,
  String depositAddress,
  String transactionHash,
  CryptoAmountResponse amount,
  int confirmations,
  int requiredConfirmations,
  UnassignedDepositStatus status,
  Instant firstSeenAt,
  @Nullable Instant droppedAt,
  Instant statusChangedAt,
  @Nullable DepositReturnResponse depositReturn) {
}
