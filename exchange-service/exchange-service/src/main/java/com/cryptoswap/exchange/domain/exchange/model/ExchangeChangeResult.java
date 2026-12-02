package com.cryptoswap.exchange.domain.exchange.model;

import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.statemachine.StateChangedEvent;
import org.jspecify.annotations.Nullable;

// A changed Exchange and the event its change publishes, if any.
public record ExchangeChangeResult(Exchange exchange, @Nullable StateChangedEvent event) {
}
