package com.cryptoswap.custody.domain.common.model;

import java.math.BigDecimal;
import java.util.Objects;

// An amount of one Asset. It refuses more decimal places than the Asset has and arithmetic
// across Assets, so no rounding or wrong-network error can enter a record (ADR-0013).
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

  public CryptoAmount plus(CryptoAmount other) {
    return new CryptoAmount(value.add(sameAsset(other).value), asset);
  }

  public CryptoAmount minus(CryptoAmount other) {
    return new CryptoAmount(value.subtract(sameAsset(other).value), asset);
  }

  public boolean isGreaterThan(CryptoAmount other) {
    return value.compareTo(sameAsset(other).value) > 0;
  }

  private CryptoAmount sameAsset(CryptoAmount other) {
    if (other.asset != asset) {
      throw new IllegalArgumentException("Cannot combine %s with %s".formatted(asset, other.asset));
    }
    return other;
  }
}
