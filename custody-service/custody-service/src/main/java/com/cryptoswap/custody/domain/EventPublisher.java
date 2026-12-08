package com.cryptoswap.custody.domain;

public interface EventPublisher<T> {

  void publish(T event);
}
