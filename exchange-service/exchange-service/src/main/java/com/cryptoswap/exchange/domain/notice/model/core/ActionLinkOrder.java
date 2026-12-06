package com.cryptoswap.exchange.domain.notice.model.core;

import java.util.Objects;

// An operator's order to email a Guest a new action link (#43): the operator's Idempotency-Key, the address the
// operator entered and the operator's reason. The address is never printed.
public record ActionLinkOrder(String idempotencyKey, String email, String reason) {

  public ActionLinkOrder {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(email, "email");
    Objects.requireNonNull(reason, "reason");
  }

  @Override
  public String toString() {
    return "ActionLinkOrder[idempotencyKey=%s]".formatted(idempotencyKey);
  }
}
