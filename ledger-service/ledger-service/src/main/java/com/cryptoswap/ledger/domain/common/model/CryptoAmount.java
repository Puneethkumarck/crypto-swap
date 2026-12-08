package com.cryptoswap.ledger.domain.common.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

public record CryptoAmount(BigDecimal value, Asset asset) {

  public CryptoAmount {
    Objects.requireNonNull(value, "value");
    Objects.requireNonNull(asset, "asset");
    if (!fitsDecimals(value, asset)) {
      throw new IllegalArgumentException(
        "%s has %d decimals, got %s".formatted(asset, asset.decimals(), value.toPlainString()));
    }
  }

  public static CryptoAmount zero(Asset asset) {
    return new CryptoAmount(BigDecimal.ZERO, asset);
  }

  public static boolean fitsDecimals(BigDecimal value, Asset asset) {
    return value.stripTrailingZeros().scale() <= asset.decimals();
  }

  public CryptoAmount add(CryptoAmount other) {
    requireSameAsset(other, "add");
    return new CryptoAmount(value.add(other.value), asset);
  }

  public CryptoAmount subtract(CryptoAmount other) {
    requireSameAsset(other, "subtract");
    return new CryptoAmount(value.subtract(other.value), asset);
  }

  public CryptoAmount negate() {
    return new CryptoAmount(value.negate(), asset);
  }

  public boolean isPositive() {
    return value.signum() > 0;
  }

  public boolean isZero() {
    return value.signum() == 0;
  }

  public CryptoAmount toAssetScale() {
    return new CryptoAmount(value.setScale(asset.decimals(), RoundingMode.UNNECESSARY), asset);
  }

  private void requireSameAsset(CryptoAmount other, String operation) {
    if (other.asset != asset) {
      throw new IllegalArgumentException("Cannot %s %s and %s".formatted(operation, asset, other.asset));
    }
  }
}
