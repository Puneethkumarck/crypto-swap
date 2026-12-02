package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// One Exchange as the Ops Console's search lists it: enough to tell which Exchange a Guest is asking about. It
// carries no action secret or hash (ADR-0009), no email and no idempotency key. transactionHash is the recorded
// deposit's, null before a deposit is recorded.
public record OpsExchangeSummaryResponse(
  UUID exchangeId,
  ExchangeStatus status,
  ExchangeStage stage,
  CryptoAmountResponse sendAmount,
  CryptoAmountResponse receiveAmount,
  String depositAddress,
  String recipientAddress,
  @Nullable String refundAddress,
  @Nullable String transactionHash,
  Instant createdAt) {
}
