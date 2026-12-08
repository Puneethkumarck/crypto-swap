package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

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
