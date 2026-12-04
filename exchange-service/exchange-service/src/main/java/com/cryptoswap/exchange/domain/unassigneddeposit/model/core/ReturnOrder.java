package com.cryptoswap.exchange.domain.unassigneddeposit.model.core;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import java.util.Objects;

// An operator's order to return an unassigned deposit: the Idempotency-Key it was posted with, the address to send
// it to, why, and who asked.
public record ReturnOrder(String idempotencyKey, String destinationAddress, String reason, UserDetails operator) {

  public ReturnOrder {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(destinationAddress, "destinationAddress");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(operator, "operator");
  }
}
