package com.cryptoswap.compliance.domain;

public interface EventHandler<T> {

  void handle(T event);
}
