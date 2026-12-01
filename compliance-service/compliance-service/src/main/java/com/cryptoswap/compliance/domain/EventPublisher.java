package com.cryptoswap.compliance.domain;

// Publishes a domain event through the outbox, inside the caller's transaction.
public interface EventPublisher<T> {

  void publish(T event);
}
