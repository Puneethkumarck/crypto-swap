package com.cryptoswap.venue.api.model;

import java.time.Instant;
import java.util.UUID;

public record DepositCreditedEvent(
  UUID depositWatchId,
  UUID exchangeId,
  String idempotencyReference,
  Asset asset,
  String transactionHash,
  CryptoAmountResponse amount,
  Instant creditedAt) {
}
