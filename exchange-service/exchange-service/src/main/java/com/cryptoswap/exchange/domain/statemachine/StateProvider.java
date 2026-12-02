package com.cryptoswap.exchange.domain.statemachine;

import java.util.UUID;

// An aggregate whose lifecycle a StateMachine guards: its public id and its current state.
public interface StateProvider<S extends Enum<?>> {

  UUID getIdentifier();

  S getCurrentState();
}
