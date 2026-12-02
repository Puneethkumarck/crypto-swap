package com.cryptoswap.exchange.api.model;

// exchange-service's Kafka topics (ADR-0014).
public final class ExchangeTopics {

  // ExchangeStatusChangedEvent, published by exchange-service: the Status topic every later consumer of an
  // Exchange's progress reads (the Notifier, Delegate webhooks; ADR-0006).
  public static final String STATUS_NOTIFICATIONS = "exchange-exchange-status-notifications";

  private ExchangeTopics() {
  }
}
