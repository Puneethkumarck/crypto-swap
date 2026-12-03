package com.cryptoswap.exchange.domain.exchange.model.events;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// custody-service reports a deposit it had notified as dropped: the vendor reports its transfer removed, failed or
// replaced (#76). exchangeId is the Exchange that held the Deposit Address when the deposit was first seen, or null
// when none did.
public record DepositDropped(@Nullable UUID exchangeId, String transferId) {

  public DepositDropped {
    Objects.requireNonNull(transferId, "transferId");
  }
}
