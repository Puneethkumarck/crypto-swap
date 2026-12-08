package com.cryptoswap.custody.domain.common.model;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Objects;

public record CryptoAmount(BigDecimal value, Asset asset) {

  public CryptoAmount {
    Objects.requireNonNull(value, "value");
    Objects.requireNonNull(asset, "asset");
    if (value.stripTrailingZeros().scale() > asset.decimals()) {
      throw new IllegalArgumentException(
        "%s has %d decimal places; %s has more".formatted(asset, asset.decimals(), value.toPlainString()));
    }
  }

  public static CryptoAmount of(String value, Asset asset) {
    return new CryptoAmount(new BigDecimal(value), asset);
  }

  public static CryptoAmount ofBaseUnits(BigInteger baseUnits, Asset asset) {
    var value = new BigDecimal(baseUnits, asset.decimals()).stripTrailingZeros();
    return new CryptoAmount(value.scale() < 0 ? value.setScale(0) : value, asset);
  }

  public CryptoAmount plus(CryptoAmount other) {
    return new CryptoAmount(value.add(sameAsset(other).value), asset);
  }

  private CryptoAmount sameAsset(CryptoAmount other) {
    if (other.asset != asset) {
      throw new IllegalArgumentException("Cannot combine %s with %s".formatted(asset, other.asset));
    }
    return other;
  }
}
