package com.cryptoswap.exchange.domain.creationpause.model;

import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import org.jspecify.annotations.Nullable;

// A changed creation pause and the event its change publishes, if any.
public record CreationPauseChangeResult(CreationPause creationPause, @Nullable StateChangedEvent event) {
}
