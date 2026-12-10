package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;

public record RecoveryOrder(String idempotencyKey, RecoveryAction action, String reason) {

  public RecoveryOrder {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(action, "action");
    Objects.requireNonNull(reason, "reason");
  }
}
