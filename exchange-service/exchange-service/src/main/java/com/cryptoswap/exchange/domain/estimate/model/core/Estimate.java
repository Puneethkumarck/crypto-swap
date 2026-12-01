package com.cryptoswap.exchange.domain.estimate.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;

// What a Guest sends and will probably receive, on a floating rate (ADR-0003), with the side they
// entered and the pair's limits. It carries no fee or Margin: both are built into the rate.
public record Estimate(Pair pair, Side side, CryptoAmount send, CryptoAmount receive, Limits limits) {

  public Estimate {
    Objects.requireNonNull(pair, "pair");
    Objects.requireNonNull(side, "side");
    Objects.requireNonNull(send, "send");
    Objects.requireNonNull(receive, "receive");
    Objects.requireNonNull(limits, "limits");
  }
}
