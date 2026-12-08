package com.cryptoswap.exchange.domain.notice.model.core;

import java.util.Objects;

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
