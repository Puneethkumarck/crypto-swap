package com.cryptoswap.exchange.domain.creationpause.model;

import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import org.jspecify.annotations.Nullable;

public record CreationPauseChangeResult(CreationPause creationPause, @Nullable StateChangedEvent event) {
}
