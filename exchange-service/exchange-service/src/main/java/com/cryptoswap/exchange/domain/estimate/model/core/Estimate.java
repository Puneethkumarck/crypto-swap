package com.cryptoswap.exchange.domain.estimate.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;

public record Estimate(Pair pair, Side side, CryptoAmount send, CryptoAmount receive, Limits limits) {

  public Estimate {
    Objects.requireNonNull(pair, "pair");
    Objects.requireNonNull(side, "side");
    Objects.requireNonNull(send, "send");
    Objects.requireNonNull(receive, "receive");
    Objects.requireNonNull(limits, "limits");
  }
}
