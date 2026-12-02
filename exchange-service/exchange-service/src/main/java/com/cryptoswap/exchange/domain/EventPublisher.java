package com.cryptoswap.exchange.domain;

import org.jspecify.annotations.Nullable;

// Publishes a domain event through the outbox, inside the caller's transaction. A transition
// declared with noAction() has no event, and publishing it does nothing.
public interface EventPublisher<T> {

  void publish(@Nullable T event);
}
