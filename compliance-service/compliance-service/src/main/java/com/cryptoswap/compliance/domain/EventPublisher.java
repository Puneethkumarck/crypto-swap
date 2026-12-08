package com.cryptoswap.compliance.domain;

public interface EventPublisher<T> {

  void publish(T event);
}
