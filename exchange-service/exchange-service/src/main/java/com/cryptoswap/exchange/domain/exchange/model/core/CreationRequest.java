package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;
import java.util.UUID;

public record CreationRequest(Channel channel, IdempotencyKey idempotencyKey, String payloadHash, UUID exchangeId) {

  public CreationRequest {
    Objects.requireNonNull(channel, "channel");
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(payloadHash, "payloadHash");
    Objects.requireNonNull(exchangeId, "exchangeId");
  }

  public boolean sameRequestAs(CreationRequest other) {
    return payloadHash.equals(other.payloadHash);
  }
}
