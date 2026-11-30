package com.cryptoswap.custody.domain.depositaddress.model.core;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

// How many Deposit Addresses each Asset's pool may hold, issued and free together.
public record PoolCapacities(Map<Asset, Integer> capacities) {

  public PoolCapacities {
    var given = new EnumMap<>(capacities);
    var missing = Arrays.stream(Asset.values()).filter(asset -> !given.containsKey(asset)).toList();
    if (!missing.isEmpty()) {
      throw new IllegalArgumentException("No Deposit Address pool capacity for " + missing);
    }
    for (var entry : given.entrySet()) {
      if (entry.getValue() < 0) {
        throw new IllegalArgumentException(
          "The %s pool capacity is negative: %d".formatted(entry.getKey(), entry.getValue()));
      }
    }
    capacities = Map.copyOf(given);
  }

  public int capacityOf(Asset asset) {
    return capacities.getOrDefault(asset, 0);
  }
}
