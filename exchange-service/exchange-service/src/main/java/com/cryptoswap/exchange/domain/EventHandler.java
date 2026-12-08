package com.cryptoswap.exchange.domain;

public interface EventHandler<T> {

  void handle(T event);
}
