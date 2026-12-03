package com.cryptoswap.exchange.domain.unassigneddeposit.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import java.util.Objects;

// custody-service reports a deposit to an address no Exchange held as dropped (#76). The deposit is as it was
// notified, with no confirmations, so a drop that arrives before its deposit can still be kept.
public record UnassignedDepositDropped(String depositAddress, SeenDeposit deposit) {

  public UnassignedDepositDropped {
    Objects.requireNonNull(depositAddress, "depositAddress");
    Objects.requireNonNull(deposit, "deposit");
  }
}
