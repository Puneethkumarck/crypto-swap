package com.cryptoswap.exchange.domain.unassigneddeposit.model.core;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import java.util.Objects;

public record ReturnOrder(String idempotencyKey, String destinationAddress, String reason, UserDetails operator) {

  public ReturnOrder {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(destinationAddress, "destinationAddress");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(operator, "operator");
  }
}
