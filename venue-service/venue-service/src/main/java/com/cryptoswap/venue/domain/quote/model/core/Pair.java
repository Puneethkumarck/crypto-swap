package com.cryptoswap.venue.domain.quote.model.core;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.exceptions.UnsupportedPairException;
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
}
