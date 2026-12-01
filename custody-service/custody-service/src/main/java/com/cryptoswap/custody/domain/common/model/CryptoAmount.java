package com.cryptoswap.custody.domain.common.model;

import java.math.BigDecimal;
import java.math.BigInteger;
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

  // An amount the vendor counts in the Asset's smallest unit (satoshi, wei), without trailing
  // zeros: 150000 satoshi is 0.0015 BTC and 2500000000 satoshi is 25 BTC.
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
