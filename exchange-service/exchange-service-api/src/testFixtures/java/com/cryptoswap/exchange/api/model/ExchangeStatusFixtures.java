package com.cryptoswap.exchange.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.time.Instant;
import java.util.UUID;

// The records exchange-service publishes on its Status topic.
@NoArgsConstructor(access = PRIVATE)
public final class ExchangeStatusFixtures {

  public static final Instant SOME_STATUS_CHANGE_TIME = Instant.parse("2026-12-02T11:15:30.123456Z");

  // An Exchange's move to Confirming once its deposit was seen.
  public static ExchangeStatusChangedEvent confirmingStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.CONFIRMING, changedAt);
  }

  // An Exchange's return to Waiting once custody-service dropped its deposit (#76).
  public static ExchangeStatusChangedEvent waitingStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.WAITING, changedAt);
  }

  // An Exchange's move to Verifying once screening held its deposit.
  public static ExchangeStatusChangedEvent verifyingStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.VERIFYING, changedAt);
  }

  // An Exchange's move to Exchanging once its clear deposit's sweep to the Venue is requested.
  public static ExchangeStatusChangedEvent exchangingStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.EXCHANGING, changedAt);
  }

  // An Exchange's move to Sending once its converted proceeds' payout is requested (#28).
  public static ExchangeStatusChangedEvent sendingStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.SENDING, changedAt);
  }

  // An Exchange's move to Finished once the Venue confirmed its payout (#28).
  public static ExchangeStatusChangedEvent finishedStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.FINISHED, changedAt);
  }

  // An Exchange's move to Failed once it cannot complete and a refund is due (#30).
  public static ExchangeStatusChangedEvent failedStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.FAILED, changedAt);
  }

  // An Exchange's move to Awaiting Approval once the fresh Estimate before the sweep drifted (#32).
  public static ExchangeStatusChangedEvent awaitingApprovalStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.AWAITING_APPROVAL, changedAt);
  }

  // An Exchange's move to Refund Pending once a refund is due and no Refund Address is on file (#31).
  public static ExchangeStatusChangedEvent refundPendingStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.REFUND_PENDING, changedAt);
  }

  // An Exchange's move to Refunded once custody-service confirmed its refund (#30).
  public static ExchangeStatusChangedEvent refundedStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.REFUNDED, changedAt);
  }

  // An Exchange's move to Expired once its deadline passed with no deposit.
  public static ExchangeStatusChangedEvent expiredStatusChanged(UUID exchangeId, Instant changedAt) {
    return new ExchangeStatusChangedEvent(exchangeId, ExchangeStatus.EXPIRED, changedAt);
  }
}
