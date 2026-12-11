package com.cryptoswap.exchange.domain.unassigneddeposit.model.core;

import com.cryptoswap.exchange.domain.common.model.UserDetails;
import java.util.Objects;

public record PostingRetryOrder(String idempotencyKey, String reason, UserDetails operator) {

  public PostingRetryOrder {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(operator, "operator");
  }
}
