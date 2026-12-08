package com.cryptoswap.custody.api.model;

import org.jspecify.annotations.Nullable;

public record AddressValidationResponse(
  AssetCode asset,
  String address,
  boolean valid,
  @Nullable AddressRefusalReason reason,
  @Nullable String message) {
}
