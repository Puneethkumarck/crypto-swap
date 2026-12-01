package com.cryptoswap.ledger.domain;

// The port the outbox adapter implements. It joins the caller's transaction and requires one.
public interface EventPublisher<T> {

  void publish(T event);
}
