package com.cryptoswap.exchange.domain.unassigneddeposit.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import java.util.Objects;

public record UnassignedDepositDropped(String depositAddress, SeenDeposit deposit) {

  public UnassignedDepositDropped {
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(deposit, "deposit");
  }
}
