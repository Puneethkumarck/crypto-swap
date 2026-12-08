package com.cryptoswap.venue.domain.statemachine;

import java.util.UUID;

public interface StateChangedEvent {

  UUID publicId();
}
