package com.cryptoswap.custody.domain.webhook.model.core;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

// The confirmations each Asset's deposit needs before the Exchange moves on; exchange-service is
// to wait for the same values (#18). Every Asset has one; 0 means the first sight is enough.
public record ConfirmationThresholds(Map<Asset, Integer> required) {

  public ConfirmationThresholds {
    var given = new EnumMap<Asset, Integer>(Asset.class);
    required.forEach((asset, count) -> {
      if (count != null) {
        given.put(asset, count);
      }
    });
    var missing = Arrays.stream(Asset.values()).filter(asset -> !given.containsKey(asset)).toList();
    if (!missing.isEmpty()) {
      throw new IllegalArgumentException("No required confirmations for " + missing);
    }
    given.forEach((asset, count) -> {
      if (count < 0) {
        throw new IllegalArgumentException(
          "The required confirmations of %s are negative: %d".formatted(asset, count));
      }
    });
    required = Map.copyOf(given);
  }

  public int requiredFor(Asset asset) {
    return required.getOrDefault(asset, 0);
  }
}
