package com.cryptoswap.exchange.domain;

import org.jspecify.annotations.Nullable;

public interface EventPublisher<T> {

  void publish(@Nullable T event);
}
