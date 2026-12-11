package com.cryptoswap.exchange.domain.exchange;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import java.util.Objects;
import java.util.Set;

public record StatusFilter(Set<Exchange.Stage> stages, boolean verifying, boolean refundPending) {

  public StatusFilter(Set<Exchange.Stage> stages, boolean verifying) {
    this(stages, verifying, false);
  }

  public StatusFilter {
    stages = Set.copyOf(Objects.requireNonNull(stages, "stages"));
  }
}
