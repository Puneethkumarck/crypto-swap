package com.cryptoswap.exchange.domain.exchange.model.events;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record DepositDropped(@Nullable UUID exchangeId, String transferId) {

  public DepositDropped {
    Objects.requireNonNull(transferId, "transferId");
  }
}
