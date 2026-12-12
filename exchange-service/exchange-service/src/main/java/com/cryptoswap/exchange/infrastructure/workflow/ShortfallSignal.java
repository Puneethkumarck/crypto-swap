package com.cryptoswap.exchange.infrastructure.workflow;

import java.util.Objects;

public record ShortfallSignal(String origin, boolean posted) {

  public ShortfallSignal {
    Objects.requireNonNull(origin, "origin");
  }

  boolean answers(String awaited) {
    return origin.equals(awaited);
  }
}
