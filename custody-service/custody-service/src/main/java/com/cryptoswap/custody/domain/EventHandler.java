package com.cryptoswap.custody.domain;

// What an inbound listener calls with the message it has mapped to a domain type.
public interface EventHandler<T> {

  void handle(T event);
}
