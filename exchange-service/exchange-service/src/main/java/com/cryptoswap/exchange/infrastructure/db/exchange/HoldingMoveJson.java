package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferState;
import org.jspecify.annotations.Nullable;

// The move of an unclaimed deposit to the holding wallet an Exchange recorded (#34), stored as one JSON value in its
// row's holding_move column, as the refund is. Amounts are decimal strings; the amount moved and the amount withheld
// share the deposit's Asset, and the fee has its own, ETH for an ERC-20 move.
public record HoldingMoveJson(
  String reference,
  String amount,
  String withheld,
  Asset asset,
  TransferState state,
  @Nullable String transactionHash,
  @Nullable String networkFee,
  @Nullable Asset networkFeeAsset) {
}
