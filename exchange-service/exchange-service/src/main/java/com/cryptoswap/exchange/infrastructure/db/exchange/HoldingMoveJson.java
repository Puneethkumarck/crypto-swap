package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferState;
import org.jspecify.annotations.Nullable;

public record HoldingMoveJson(
  String reference,
  @Nullable Integer attempt,
  String amount,
  String withheld,
  Asset asset,
  TransferState state,
  @Nullable String transactionHash,
  @Nullable String networkFee,
  @Nullable Asset networkFeeAsset) {
}
