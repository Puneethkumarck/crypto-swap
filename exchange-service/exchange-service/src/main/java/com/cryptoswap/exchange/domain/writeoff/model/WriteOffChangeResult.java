package com.cryptoswap.exchange.domain.writeoff.model;

import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;
import org.jspecify.annotations.Nullable;

public record WriteOffChangeResult(WriteOff writeOff, @Nullable StateChangedEvent event) {
}
