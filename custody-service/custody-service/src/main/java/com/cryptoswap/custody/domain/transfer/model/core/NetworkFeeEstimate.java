package com.cryptoswap.custody.domain.transfer.model.core;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import java.util.Objects;

// The network fee one transfer of asset would cost now, in the Asset the fee is paid in.
public record NetworkFeeEstimate(Asset asset, CryptoAmount fee) {

  public NetworkFeeEstimate {
    Objects.requireNonNull(asset, "asset");
    Objects.requireNonNull(fee, "fee");
    if (fee.asset() != asset.feeAsset()) {
      throw new IllegalArgumentException("A fee for %s is paid in %s, not %s".formatted(asset, asset.feeAsset(),
        fee.asset()));
    }
  }
}
