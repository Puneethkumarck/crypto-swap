package com.cryptoswap.venue.domain;

public interface EventHandler<T> {

  void handle(T event);
}
