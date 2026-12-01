package com.cryptoswap.venue.domain.depositwatch.model.events;

import com.cryptoswap.venue.domain.common.model.Asset;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import java.time.Instant;
import java.util.UUID;

// The Venue credited a watched deposit. creditedAt is when venue-service saw the credit.
public record DepositCredited(
  UUID exchangeId,
  String idempotencyReference,
  Asset asset,
  String transactionHash,
  CryptoAmount amount,
  Instant creditedAt) {
}
