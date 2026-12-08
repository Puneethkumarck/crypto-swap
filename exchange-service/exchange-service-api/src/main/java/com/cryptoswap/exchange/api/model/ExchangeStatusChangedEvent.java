package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.UUID;

public record ExchangeStatusChangedEvent(UUID exchangeId, ExchangeStatus status, Instant changedAt) {
}
