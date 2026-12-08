package com.cryptoswap.ledger.domain;

public interface EventHandler<T> {

  void handle(T event);
}
