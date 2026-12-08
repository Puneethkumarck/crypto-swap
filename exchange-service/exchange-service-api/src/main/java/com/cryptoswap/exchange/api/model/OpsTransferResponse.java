package com.cryptoswap.exchange.api.model;

import org.jspecify.annotations.Nullable;

public record OpsTransferResponse(
  OpsTransferKind kind,
  String reference,
  CryptoAmountResponse amount,
  @Nullable CryptoAmountResponse withheld,
  @Nullable String destinationAddress,
  OpsTransferState state,
  @Nullable String transactionHash,
  @Nullable CryptoAmountResponse networkFee,
  @Nullable String venueWithdrawalReference,
  @Nullable CryptoAmountResponse amountReceived,
  @Nullable String failureReason) {
}
