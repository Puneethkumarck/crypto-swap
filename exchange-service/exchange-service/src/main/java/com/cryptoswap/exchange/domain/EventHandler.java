package com.cryptoswap.exchange.domain;

// Handles an inbound event; message listeners call it once they have validated and mapped the message.
public interface EventHandler<T> {

  void handle(T event);
}
