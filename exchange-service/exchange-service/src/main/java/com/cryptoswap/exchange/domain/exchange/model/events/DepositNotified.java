package com.cryptoswap.exchange.domain.exchange.model.events;

import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// custody-service saw a deposit (ADR-0014). exchangeId is the Exchange that held the Deposit Address when the
// deposit was first seen, or null when none did.
public record DepositNotified(@Nullable UUID exchangeId, SeenDeposit deposit) {

  public DepositNotified {
    Objects.requireNonNull(deposit, "deposit");
  }
}
