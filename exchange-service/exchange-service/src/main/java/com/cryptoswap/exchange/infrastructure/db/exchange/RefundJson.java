package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferState;
import org.jspecify.annotations.Nullable;

// The refund transfer an Exchange recorded (#30), stored as one JSON value in its row's refund column, as the sweep
// is. Amounts are decimal strings; the amount sent and the amount withheld share the deposit's Asset, and the fee has
// its own, ETH for an ERC-20 refund.
public record RefundJson(
  String reference,
  String amount,
  String withheld,
  Asset asset,
  String destinationAddress,
  TransferState state,
  @Nullable String transactionHash,
  @Nullable String networkFee,
  @Nullable Asset networkFeeAsset) {
}
