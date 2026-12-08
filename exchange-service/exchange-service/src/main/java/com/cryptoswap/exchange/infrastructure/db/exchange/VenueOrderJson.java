package com.cryptoswap.exchange.infrastructure.db.exchange;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderState;
import org.jspecify.annotations.Nullable;

public record VenueOrderJson(
  int number,
  String reference,
  String amount,
  Asset asset,
  Asset receiveAsset,
  VenueOrderState state,
  @Nullable String venueOrderReference,
  @Nullable String sold,
  @Nullable String unfilled,
  @Nullable String tradableRemainder,
  @Nullable String proceeds,
  @Nullable String venueFee,
  @Nullable String failureReason) {
}
