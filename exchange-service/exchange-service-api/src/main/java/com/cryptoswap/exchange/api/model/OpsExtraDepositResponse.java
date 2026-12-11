package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record OpsExtraDepositResponse(
  UUID extraDepositId,
  ExtraDepositKind kind,
  String transferId,
  String transactionHash,
  CryptoAmountResponse amount,
  int confirmations,
  int requiredConfirmations,
  ExtraDepositStatus status,
  boolean open,
  boolean belowMinimum,
  boolean delayed,
  boolean returnable,
  boolean retryOffered,
  Instant firstSeenAt,
  @Nullable Instant droppedAt,
  @Nullable OpsExtraDepositReturnResponse depositReturn,
  @Nullable OpsExtraDepositOrderResponse pendingOrder) {
}
