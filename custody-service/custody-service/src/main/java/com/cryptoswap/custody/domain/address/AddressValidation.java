package com.cryptoswap.custody.domain.address;

import com.cryptoswap.custody.domain.common.model.Asset;
import org.jspecify.annotations.Nullable;

// The answer to "can this address receive this Asset?"; a refusal says why.
public record AddressValidation(
  Asset asset,
  String address,
  boolean valid,
  @Nullable AddressRefusalReason reason,
  @Nullable String message) {

  public static AddressValidation valid(Asset asset, String address) {
    return new AddressValidation(asset, address, true, null, null);
  }

  public static AddressValidation refused(Asset asset, String address, AddressRefusalReason reason,
    String message) {
    return new AddressValidation(asset, address, false, reason, message);
  }
}
