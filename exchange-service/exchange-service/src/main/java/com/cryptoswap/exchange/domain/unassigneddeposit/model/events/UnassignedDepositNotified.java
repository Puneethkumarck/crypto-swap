package com.cryptoswap.exchange.domain.unassigneddeposit.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import java.util.Objects;

public record UnassignedDepositNotified(String depositAddress, SeenDeposit deposit) {

  public UnassignedDepositNotified {
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(deposit, "deposit");
  }
}
