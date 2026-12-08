package com.cryptoswap.exchange.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.UUID;

@NoArgsConstructor(access = PRIVATE)
public final class ExchangeStatusFixtures {

  public static final Instant SOME_STATUS_CHANGE_TIME = Instant.parse("2026-12-02T11:15:30.123456Z");

  public static ExchangeStatusChangedEvent confirmingStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.CONFIRMING, changedAt);
  }

  public static ExchangeStatusChangedEvent waitingStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.WAITING, changedAt);
  }

  public static ExchangeStatusChangedEvent verifyingStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.VERIFYING, changedAt);
  }

  public static ExchangeStatusChangedEvent exchangingStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.EXCHANGING, changedAt);
  }

  public static ExchangeStatusChangedEvent sendingStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.SENDING, changedAt);
  }

  public static ExchangeStatusChangedEvent finishedStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.FINISHED, changedAt);
  }

  public static ExchangeStatusChangedEvent failedStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.FAILED, changedAt);
  }

  public static ExchangeStatusChangedEvent awaitingApprovalStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.AWAITING_APPROVAL, changedAt);
  }

  public static ExchangeStatusChangedEvent refundPendingStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.REFUND_PENDING, changedAt);
  }

  public static ExchangeStatusChangedEvent refundedStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.REFUNDED, changedAt);
  }

  public static ExchangeStatusChangedEvent expiredStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.EXPIRED, changedAt);
  }
}
