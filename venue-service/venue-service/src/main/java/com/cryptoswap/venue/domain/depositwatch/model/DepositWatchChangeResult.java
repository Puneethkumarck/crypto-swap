package com.cryptoswap.venue.domain.depositwatch.model;

import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;
import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import org.jspecify.annotations.Nullable;

public record DepositWatchChangeResult(DepositWatch depositWatch, @Nullable StateChangedEvent event) {
}
