package com.cryptoswap.exchange.domain.statemachine;

import java.util.UUID;

public interface StateChangedEvent {

  UUID publicId();
}
