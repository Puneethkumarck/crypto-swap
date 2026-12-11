package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

public record ExtraDepositMinimums(Map<Asset, BigDecimal> perAsset) {

  public ExtraDepositMinimums {
    perAsset = Map.copyOf(checked(Objects.requireNonNull(perAsset, "perAsset")));
  }

  public CryptoAmount of(Asset asset) {
    return new CryptoAmount(Objects.requireNonNull(perAsset.get(asset), asset::name), asset);
  }

  public boolean isBelow(CryptoAmount amount) {
    return amount.isLessThan(of(amount.asset()));
  }

  private static Map<Asset, BigDecimal> checked(Map<Asset, BigDecimal> perAsset) {
    var missing = Arrays.stream(Asset.values()).filter(asset -> perAsset.get(asset) == null).toList();
    if (!missing.isEmpty()) {
      throw new IllegalArgumentException("A minimum returnable amount is missing for " + missing);
    }
    var sorted = new EnumMap<Asset, BigDecimal>(Asset.class);
    perAsset.forEach((asset, minimum) -> {
      if (minimum.signum() <= 0) {
        throw new IllegalArgumentException("%s's minimum returnable amount must be positive, got %s"
          .formatted(asset, minimum));
      }
      sorted.put(asset, minimum);
    });
    return sorted;
  }
}
