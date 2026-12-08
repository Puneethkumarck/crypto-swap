package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;

public record RefundAddressOrder(String idempotencyKey, String refundAddress, String reason) {

  public RefundAddressOrder {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(refundAddress, "refundAddress");
    Objects.requireNonNull(reason, "reason");
  }
}
