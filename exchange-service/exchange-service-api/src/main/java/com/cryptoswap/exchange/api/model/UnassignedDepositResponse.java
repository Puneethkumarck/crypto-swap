package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A deposit custody-service saw at a Deposit Address no Exchange held: the vendor's transfer ID, the address, the
// transaction hash, the amount received, its confirmations and the count its Asset needs, its status and when that
// last changed, when custody-service reported it dropped (a deposit dropped is never returned), and its latest
// return, if any.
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
