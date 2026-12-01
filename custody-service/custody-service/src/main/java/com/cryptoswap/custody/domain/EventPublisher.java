package com.cryptoswap.custody.domain;

// The port the outbox adapter implements. It is called inside the transaction of the state
// change it announces, and refuses to run outside one.
public interface EventPublisher<T> {

  void publish(T event);
}
