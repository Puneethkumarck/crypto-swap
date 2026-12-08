package com.cryptoswap.custody.domain.depositaddress.model.core;

import com.cryptoswap.custody.domain.common.model.Asset;

public record DepositAddressPool(Asset asset, int capacity, long remaining) {

  public static DepositAddressPool of(Asset asset, int capacity, long held) {
    return new DepositAddressPool(asset, capacity, Math.max(0, capacity - held));
  }
}
