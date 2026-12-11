package com.cryptoswap.exchange.api.model;

import org.jspecify.annotations.Nullable;

public record OpsExtraDepositHoldingTransferResponse(
  int attempt,
  String reference,
  @Nullable String destinationAddress,
  CryptoAmountResponse amount,
  CryptoAmountResponse withheld,
  OpsTransferState state,
  @Nullable String transactionHash,
  @Nullable CryptoAmountResponse networkFee) {
}
