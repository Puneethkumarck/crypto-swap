package com.cryptoswap.exchange.domain.exchange.model.core;

import java.util.Objects;
import java.util.UUID;

// A creation's idempotency key bound to the Exchange ID it creates, before any other service is
// asked, so a retry reuses the same Exchange ID and so the same Deposit Address. It is not an
// Exchange: a refused creation leaves this binding and no Exchange.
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
