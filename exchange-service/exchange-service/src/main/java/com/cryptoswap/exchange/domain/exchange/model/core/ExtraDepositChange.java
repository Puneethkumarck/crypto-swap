package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record ExtraDepositChange(ExtraDeposit deposit, @Nullable StateChangedEvent event) {

  public ExtraDepositChange {
    Objects.requireNonNull(deposit, "deposit");
  }
}
