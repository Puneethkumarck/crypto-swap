package com.cryptoswap.exchange.api.model;

import org.jspecify.annotations.Nullable;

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
