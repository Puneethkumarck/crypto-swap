package com.cryptoswap.custody.domain.statemachine;

import java.util.UUID;

// An event a transition emits, about the aggregate with this public id.
public interface StateChangedEvent {

  UUID publicId();
}
