package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record DepositNotified(@Nullable UUID exchangeId, SeenDeposit deposit) {

  public DepositNotified {
    Objects.requireNonNull(deposit, "deposit");
  }
}
