package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.TransferState;
import org.jspecify.annotations.Nullable;

// The sweep transfer an Exchange recorded, stored as one JSON value in its row's sweep column, as the deposit is.
// Amounts are decimal strings, since a JSON number may be read back as a double and lose digits; the fee has its own
// Asset, ETH for an ERC-20 sweep.
public record SweepJson(
  String reference,
  String amount,
  Asset asset,
  String destinationAddress,
  TransferState state,
  @Nullable String transactionHash,
  @Nullable String networkFee,
  @Nullable Asset networkFeeAsset) {
}
