package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferState;
import org.jspecify.annotations.Nullable;

public record PayoutJson(
  String reference,
  @Nullable Integer attempt,
  String amount,
  Asset asset,
  String recipientAddress,
  TransferState state,
  @Nullable String venueWithdrawalReference,
  @Nullable String transactionHash,
  @Nullable String networkFee,
  @Nullable String paidOut,
  @Nullable String failureReason) {
}
