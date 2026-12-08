package com.cryptoswap.custody.domain;

public interface EventHandler<T> {

  void handle(T event);
}
