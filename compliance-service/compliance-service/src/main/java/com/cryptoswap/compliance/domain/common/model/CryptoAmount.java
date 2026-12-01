package com.cryptoswap.compliance.domain.common.model;

import java.math.BigDecimal;
import java.util.Objects;

public record CryptoAmount(BigDecimal value, Asset asset) {

  public CryptoAmount {
    Objects.requireNonNull(value, "value");
    Objects.requireNonNull(asset, "asset");
    if (value.stripTrailingZeros().scale() > asset.decimals()) {
      throw new IllegalArgumentException(
        "%s has %d decimals, got %s".formatted(asset, asset.decimals(), value.toPlainString()));
    }
  }

  public CryptoAmount add(CryptoAmount other) {
    if (other.asset != asset) {
      throw new IllegalArgumentException("Cannot add %s to %s".formatted(other.asset, asset));
    }
    return new CryptoAmount(value.add(other.value), asset);
  }
}
