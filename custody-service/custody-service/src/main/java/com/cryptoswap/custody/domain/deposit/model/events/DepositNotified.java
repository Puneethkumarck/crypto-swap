package com.cryptoswap.custody.domain.deposit.model.events;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.statemachine.StateChangedEvent;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A deposit was first seen, or gained confirmations. publicId is the deposit's, which stays in
// custody-service. Without an Exchange ID it is keyed by its Deposit Address (ADR-0014).
public record DepositNotified(
  UUID publicId,
  @Nullable UUID exchangeId,
  String depositAddress,
  String transferId,
  String transactionHash,
  int confirmations,
  CryptoAmount amount,
  Instant firstSeenAt) implements StateChangedEvent {

  public String key() {
    return exchangeId != null ? exchangeId.toString() : depositAddress;
  }
}
