package com.cryptoswap.ledger.domain;

// The port inbound listeners call.
public interface EventHandler<T> {

  void handle(T event);
}
