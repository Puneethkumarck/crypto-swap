package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;

// An operator's order to put a Refund Address on file for an Exchange (#42): the Idempotency-Key it was posted with,
// the address and why. Every order is kept, so a retry of any of them is answered as it was. Who gave it is in the
// operator audit trail, not here.
public record RefundAddressOrder(String idempotencyKey, String refundAddress, String reason) {

  public RefundAddressOrder {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(refundAddress, "refundAddress");
    Objects.requireNonNull(reason, "reason");
  }
}
