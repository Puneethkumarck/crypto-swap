package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.List;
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
  boolean underReview,
  boolean belowMinimum,
  boolean delayed,
  boolean returnable,
  boolean retryOffered,
  Instant firstSeenAt,
  @Nullable Instant droppedAt,
  @Nullable OpsExtraDepositReturnResponse depositReturn,
  @Nullable OpsExtraDepositOrderResponse pendingOrder,
  List<OpsCooldownReviewActionResponse> reviewActions,
  boolean reportDue,
  @Nullable Instant reportMadeAt,
  boolean refundPending,
  @Nullable Instant awaitingAddressSince,
  @Nullable OpsExtraDepositHoldingTransferResponse holdingMove,
  @Nullable OpsExtraDepositHoldingTransferResponse holdingRefund,
  boolean closed) {
}
