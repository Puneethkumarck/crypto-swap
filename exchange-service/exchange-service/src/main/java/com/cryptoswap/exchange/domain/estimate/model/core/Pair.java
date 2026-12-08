package com.cryptoswap.exchange.domain.estimate.model.core;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exceptions.UnsupportedPairException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public record Pair(Asset send, Asset receive) {

  public Pair {
    Objects.requireNonNull(send, "send");
    Objects.requireNonNull(receive, "receive");
    if (send == receive) {
      throw UnsupportedPairException.sameAssetOnBothSides(send);
    }
  }

  public static List<Pair> all() {
    return Arrays.stream(Asset.values())
      .flatMap(send -> Arrays.stream(Asset.values()).filter(receive -> receive != send)
        .map(receive -> new Pair(send, receive)))
      .toList();
  }

  @Override
  public String toString() {
    return send + " to " + receive;
  }
}
