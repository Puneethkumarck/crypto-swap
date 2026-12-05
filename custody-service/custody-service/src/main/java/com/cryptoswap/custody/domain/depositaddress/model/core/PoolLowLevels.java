package com.cryptoswap.custody.domain.depositaddress.model.core;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

// Below how many remaining addresses each Asset's pool raises its alert (#46). From 0, which never alerts, to the
// pool's capacity.
public record PoolLowLevels(Map<Asset, Integer> levels) {

  public PoolLowLevels {
    var given = new EnumMap<Asset, Integer>(Asset.class);
    levels.forEach((asset, level) -> {
      if (level != null) {
        given.put(asset, level);
      }
    });
    var missing = Arrays.stream(Asset.values()).filter(asset -> !given.containsKey(asset)).toList();
    if (!missing.isEmpty()) {
      throw new IllegalArgumentException("No Deposit Address pool low level for " + missing);
    }
    for (var entry : given.entrySet()) {
      if (entry.getValue() < 0) {
        throw new IllegalArgumentException(
          "The %s pool low level is negative: %d".formatted(entry.getKey(), entry.getValue()));
      }
    }
    levels = Map.copyOf(given);
  }

  // The levels, each checked against its pool's capacity.
  public static PoolLowLevels within(Map<Asset, Integer> levels, PoolCapacities capacities) {
    var lowLevels = new PoolLowLevels(levels);
    for (var asset : Asset.values()) {
      var level = lowLevels.levelOf(asset);
      var capacity = capacities.capacityOf(asset);
      if (level > capacity) {
        throw new IllegalArgumentException(
          "The %s pool low level %d is above its capacity %d".formatted(asset, level, capacity));
      }
    }
    return lowLevels;
  }

  public int levelOf(Asset asset) {
    return levels.getOrDefault(asset, 0);
  }

  public boolean isLow(DepositAddressPool pool) {
    return pool.remaining() < levelOf(pool.asset());
  }
}
