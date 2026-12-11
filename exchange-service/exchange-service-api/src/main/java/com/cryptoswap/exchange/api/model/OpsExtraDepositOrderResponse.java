package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record OpsExtraDepositOrderResponse(
  OpsExtraDepositOrderKind kind,
  @Nullable String destinationAddress,
  String reason,
  String operator,
  @Nullable CryptoAmountResponse feeEstimate,
  Instant orderedAt) {
}
