package com.cryptoswap.exchange.domain.unassigneddeposit.model;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.DepositReturn;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// An unassigned deposit as the Ops Console lists it: every field, its status and when it last changed, and its
// latest return, if any.
public record UnassignedDepositSummary(
  UUID publicId,
  String transferId,
  String depositAddress,
  String transactionHash,
  CryptoAmount amount,
  int confirmations,
  int requiredConfirmations,
  UnassignedDeposit.Status status,
  Instant firstSeenAt,
  @Nullable Instant droppedAt,
  Instant statusChangedAt,
  @Nullable DepositReturn depositReturn) {

  public UnassignedDepositSummary {
    Objects.requireNonNull(publicId, "publicId");
    Objects.requireNonNull(transferId, "transferId");
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(transactionHash, "transactionHash");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(firstSeenAt, "firstSeenAt");
    Objects.requireNonNull(statusChangedAt, "statusChangedAt");
  }
}
