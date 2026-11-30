package com.cryptoswap.venue.domain.quote;

import com.cryptoswap.venue.domain.common.model.Asset;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

public record Pair(Asset send, Asset receive) {

  public Pair {
    Objects.requireNonNull(send, "send");
    Objects.requireNonNull(receive, "receive");
    if (send == receive) {
      throw new UnsupportedPairException("A pair needs two different Assets, got %s and %s".formatted(send, receive));
    }
  }

  public static List<Pair> all() {
    return Arrays.stream(Asset.values())
      .flatMap(send -> Arrays.stream(Asset.values()).filter(receive -> receive != send)
        .map(receive -> new Pair(send, receive)))
      .toList();
  }
}
