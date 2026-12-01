package com.cryptoswap.custody.domain.deposit.model.events;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A deposit was first seen, or gained confirmations. Without an Exchange ID it is keyed by its
// Deposit Address (ADR-0014).
public record DepositNotified(
  @Nullable UUID exchangeId,
  String depositAddress,
  String transferId,
  String transactionHash,
  int confirmations,
  CryptoAmount amount,
  Instant firstSeenAt) {

  public String key() {
    return exchangeId != null ? exchangeId.toString() : depositAddress;
  }
}
