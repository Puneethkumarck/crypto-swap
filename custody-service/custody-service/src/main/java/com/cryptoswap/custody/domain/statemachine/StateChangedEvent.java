package com.cryptoswap.custody.domain.statemachine;

import java.util.UUID;

public interface StateChangedEvent {

  UUID publicId();
}
