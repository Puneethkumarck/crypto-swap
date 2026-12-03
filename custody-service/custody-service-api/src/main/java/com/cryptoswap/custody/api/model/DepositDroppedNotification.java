package com.cryptoswap.custody.api.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A deposit custody-service had notified (DepositNotification) that the custody vendor now reports
// removed, failed or replaced: a re-org dropped its transaction, the transaction failed, or another
// transfer replaced it. Published once per deposit on CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS
// through the outbox, keyed as its deposit notifications were: by the Exchange ID the deposit was
// first seen with, or by the Deposit Address when there was none, and then exchangeId is null
// (ADR-0014). transferId, transactionHash, asset and amount are the dropped deposit's.
public record DepositDroppedNotification(
  @Nullable UUID exchangeId,
  String depositAddress,
  String transferId,
  String transactionHash,
  AssetCode asset,
  BigDecimal amount,
  Instant droppedAt) {
}
