package com.cryptoswap.exchange.api.model;

import org.jspecify.annotations.Nullable;

// The latest return of an unassigned deposit: its attempt, where it is sent, why and by whom, the amount sent and the
// amount withheld toward the network fee (zero for USDT and USDC, whose ETH fee is ours), and custody-service's
// result: the send's hash and network fee, or why it failed.
public record DepositReturnResponse(
  int attempt,
  String destinationAddress,
  String reason,
  String requestedBy,
  CryptoAmountResponse amount,
  CryptoAmountResponse withheld,
  @Nullable String transactionHash,
  @Nullable CryptoAmountResponse networkFee,
  @Nullable String failureReason) {
}
