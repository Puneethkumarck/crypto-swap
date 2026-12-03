package com.cryptoswap.exchange.domain.unassigneddeposit.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import java.util.Objects;

// custody-service saw a deposit at a Deposit Address no Exchange held (ADR-0014).
public record UnassignedDepositNotified(String depositAddress, SeenDeposit deposit) {

  public UnassignedDepositNotified {
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(deposit, "deposit");
  }
}
