package com.cryptoswap.exchange.domain.common.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

// An amount of one Asset (ADR-0013). The value is kept without trailing zeros, so two amounts of the
// same Asset and value are equal whatever scale they were written with; it never has more decimal
// places than its Asset, and amounts of two Assets are never compared.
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

  public boolean isLessThan(CryptoAmount other) {
    return compareTo(other) < 0;
  }

  public boolean isGreaterThan(CryptoAmount other) {
    return compareTo(other) > 0;
  }

  // The larger of two amounts of one Asset. Static, so that MapStruct does not take it for a fluent
  // setter of a property named max.
  public static CryptoAmount larger(CryptoAmount first, CryptoAmount second) {
    return first.isLessThan(second) ? second : first;
  }

  // The value as a decimal string with no exponent, such as 0.00010061.
  public String toPlainString() {
    return value.toPlainString();
  }

  @Override
  public String toString() {
    return toPlainString() + " " + asset;
  }

  private int compareTo(CryptoAmount other) {
    if (other.asset != asset) {
      throw new IllegalArgumentException("Cannot compare %s with %s".formatted(asset, other.asset));
    }
    return value.compareTo(other.value);
  }
}
