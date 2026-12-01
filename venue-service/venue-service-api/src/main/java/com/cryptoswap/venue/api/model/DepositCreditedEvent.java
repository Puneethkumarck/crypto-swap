package com.cryptoswap.venue.api.model;

import java.time.Instant;
import java.util.UUID;

// The Venue has credited the deposit a WatchDepositCommand asked about. Published on
// VenueTopics.DEPOSIT_WATCH_STATUS_NOTIFICATIONS, keyed by the Exchange ID (ADR-0014). The amount is
// what the Venue credited, in the Asset; creditedAt is when venue-service saw the credit. depositWatchId
// is the public id of the watch the command opened.
public record DepositCreditedEvent(
  UUID depositWatchId,
  UUID exchangeId,
  String idempotencyReference,
  Asset asset,
  String transactionHash,
  CryptoAmountResponse amount,
  Instant creditedAt) {
}
