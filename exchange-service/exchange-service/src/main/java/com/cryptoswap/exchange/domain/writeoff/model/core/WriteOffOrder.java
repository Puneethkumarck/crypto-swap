package com.cryptoswap.exchange.domain.writeoff.model.core;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import java.util.Objects;

public record WriteOffOrder(String idempotencyKey, WriteOffAction action, String reason, UserDetails operator) {

  public WriteOffOrder {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(action, "action");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(operator, "operator");
  }

  public boolean asksTheSameAs(WriteOffOrder other) {
    return action == other.action && reason.equals(other.reason);
  }
}
