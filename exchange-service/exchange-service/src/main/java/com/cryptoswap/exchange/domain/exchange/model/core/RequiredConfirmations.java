package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.Asset;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

public record RequiredConfirmations(Map<Asset, Integer> perAsset) {

  public RequiredConfirmations {
    perAsset = Map.copyOf(checked(Objects.requireNonNull(perAsset, "perAsset")));
  }

  public int of(Asset asset) {
    return Objects.requireNonNull(perAsset.get(asset), asset::name);
  }

  private static Map<Asset, Integer> checked(Map<Asset, Integer> perAsset) {
    var missing = Arrays.stream(Asset.values()).filter(asset -> !perAsset.containsKey(asset)).toList();
    if (!missing.isEmpty()) {
      throw new IllegalArgumentException("Required confirmations are missing for " + missing);
    }
    var sorted = new EnumMap<Asset, Integer>(perAsset);
    sorted.forEach((asset, count) -> {
      if (count < 1) {
        throw new IllegalArgumentException("%s needs at least one confirmation, got %s".formatted(asset, count));
      }
    });
    return sorted;
  }
}
