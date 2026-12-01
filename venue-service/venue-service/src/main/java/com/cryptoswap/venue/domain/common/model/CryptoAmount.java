package com.cryptoswap.venue.domain.common.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

// The value is kept without trailing zeros, so two amounts of the same Asset and value are equal
// whatever scale they were written with.
public record CryptoAmount(BigDecimal value, Asset asset) {

  public CryptoAmount {
    Objects.requireNonNull(value, "value");
    Objects.requireNonNull(asset, "asset");
    value = value.stripTrailingZeros();
    if (value.scale() > asset.decimals()) {
      throw new IllegalArgumentException(
        "%s has %d decimals, got %s".formatted(asset, asset.decimals(), value.toPlainString()));
    }
  }

  public static CryptoAmount roundedUp(BigDecimal value, Asset asset) {
    return new CryptoAmount(value.setScale(asset.decimals(), RoundingMode.UP), asset);
  }

  public static CryptoAmount roundedDown(BigDecimal value, Asset asset) {
    return new CryptoAmount(value.setScale(asset.decimals(), RoundingMode.DOWN), asset);
  }

  // minuend less subtrahend, both of one Asset. Static, so that MapStruct never takes it for a setter.
  public static CryptoAmount difference(CryptoAmount minuend, CryptoAmount subtrahend) {
    if (minuend.asset != subtrahend.asset) {
      throw new IllegalArgumentException(
        "Cannot subtract %s from %s".formatted(subtrahend.asset, minuend.asset));
    }
    return new CryptoAmount(minuend.value.subtract(subtrahend.value), minuend.asset);
  }

  public boolean isLessThan(CryptoAmount other) {
    if (other.asset != asset) {
      throw new IllegalArgumentException("Cannot compare %s with %s".formatted(other.asset, asset));
    }
    return value.compareTo(other.value) < 0;
  }

  public boolean isPositive() {
    return value.signum() > 0;
  }
}
