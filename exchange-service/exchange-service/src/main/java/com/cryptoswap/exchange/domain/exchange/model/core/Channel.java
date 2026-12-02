package com.cryptoswap.exchange.domain.exchange.model.core;

// Where an Exchange was created (ADR-0006). Idempotency keys are scoped to it, since a Guest has no
// account to scope them to (ADR-0012). Delegates will add their own channel.
public enum Channel {
  WEB
}
