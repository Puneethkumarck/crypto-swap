package com.cryptoswap.exchange.api.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// One Exchange as an operator views it: its Status and internal Stage, its amounts and addresses, its recorded
// deposit (null before one is recorded) and its Stage history, oldest first. delayed is true while it waits for an
// operator because a step took longer than it should (ADR-0024). It carries no action secret or hash (ADR-0009),
// no email and no idempotency key.
public record OpsExchangeResponse(
  UUID exchangeId,
  ExchangeStatus status,
  ExchangeStage stage,
  Side side,
  CryptoAmountResponse sendAmount,
  CryptoAmountResponse receiveAmount,
  String depositAddress,
  String recipientAddress,
  @Nullable String refundAddress,
  Instant depositDeadline,
  Instant createdAt,
  boolean delayed,
  @Nullable OpsDepositResponse deposit,
  List<StageHistoryResponse> stageHistory) {
}
