package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.UUID;

// An Exchange's Status changed, at changedAt (ADR-0006, ADR-0014). Published by exchange-service through its
// outbox on ExchangeTopics.STATUS_NOTIFICATIONS, keyed by the Exchange ID, once for every change of Status;
// creation into Waiting is not a change and publishes none.
public record ExchangeStatusChangedEvent(UUID exchangeId, ExchangeStatus status, Instant changedAt) {
}
