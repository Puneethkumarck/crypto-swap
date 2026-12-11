package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;

public record HeldRefundAddressOrder(String idempotencyKey, HeldRefundAddressOutcome outcome, String refundAddress,
  String reason) {

  public HeldRefundAddressOrder {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(outcome, "outcome");
    Objects.requireNonNull(refundAddress, "refundAddress");
    Objects.requireNonNull(reason, "reason");
  }
}
