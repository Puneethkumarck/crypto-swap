package com.cryptoswap.exchange.infrastructure.db.unassigneddeposit;

import com.cryptoswap.exchange.domain.common.model.Asset;
import org.jspecify.annotations.Nullable;

// The latest return of an unassigned deposit, stored as one JSON value in its row's deposit_return column (a nested
// value object with no identity of its own). Amounts are decimal strings, since a JSON number may be read back as a
// double and lose digits; the amount sent and withheld are in the deposit's Asset, the network fee in its own.
public record DepositReturnJson(
  int attempt,
  String idempotencyKey,
  String destinationAddress,
  String reason,
  String requestedBy,
  String amount,
  String withheld,
  Asset asset,
  @Nullable String transactionHash,
  @Nullable String networkFee,
  @Nullable Asset networkFeeAsset,
  @Nullable String failureReason) {
}
