package com.cryptoswap.exchange.domain.statemachine;

import java.util.UUID;

public interface StateProvider<S extends Enum<?>> {

  UUID getIdentifier();

  S getCurrentState();
}
