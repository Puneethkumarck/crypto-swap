package com.cryptoswap.ledger.domain;

public interface EventPublisher<T> {

  void publish(T event);
}
