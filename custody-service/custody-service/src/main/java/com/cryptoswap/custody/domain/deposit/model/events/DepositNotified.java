package com.cryptoswap.custody.domain.deposit.model.events;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.statemachine.StateChangedEvent;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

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
