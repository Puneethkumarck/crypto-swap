package com.cryptoswap.exchange.api.model;

import org.jspecify.annotations.Nullable;

public record OpsVenueOrderResponse(
  int number,
  String reference,
  CryptoAmountResponse amount,
  Asset receiveAsset,
  OpsTransferState state,
  @Nullable String venueOrderReference,
  @Nullable CryptoAmountResponse sold,
  @Nullable CryptoAmountResponse unfilled,
  @Nullable CryptoAmountResponse tradableRemainder,
  @Nullable CryptoAmountResponse proceeds,
  @Nullable CryptoAmountResponse venueFee,
  @Nullable String failureReason) {
}
