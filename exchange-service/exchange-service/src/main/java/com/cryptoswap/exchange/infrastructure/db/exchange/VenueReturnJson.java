package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferState;
import org.jspecify.annotations.Nullable;

public record VenueReturnJson(
  String reference,
  int attempt,
  String amount,
  Asset asset,
  String refundAddress,
  TransferState state,
  @Nullable String venueWithdrawalReference,
  @Nullable String transactionHash,
  @Nullable String networkFee,
  @Nullable String amountReceived,
  @Nullable String failureReason) {
}
