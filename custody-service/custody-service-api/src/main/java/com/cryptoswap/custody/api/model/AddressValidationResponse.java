package com.cryptoswap.custody.api.model;

import org.jspecify.annotations.Nullable;

// A refusal carries a reason and a message a Guest can act on; a valid answer carries neither.
public record AddressValidationResponse(
  AssetCode asset,
  String address,
  boolean valid,
  @Nullable AddressRefusalReason reason,
  @Nullable String message) {
}
