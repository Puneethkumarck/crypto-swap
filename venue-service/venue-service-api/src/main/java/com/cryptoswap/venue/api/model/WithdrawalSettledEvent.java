package com.cryptoswap.venue.api.model;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record WithdrawalSettledEvent(
  UUID withdrawalId,
  UUID exchangeId,
  String idempotencyReference,
  CryptoAmountResponse amount,
  String address,
  WithdrawalOutcome outcome,
  @Nullable String venueWithdrawalReference,
  @Nullable String transactionHash,
  @Nullable CryptoAmountResponse fee,
  @Nullable String failureReason,
  Instant settledAt) {
}
