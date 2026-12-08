package com.cryptoswap.custody.domain.deposit.model.events;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import com.cryptoswap.custody.domain.statemachine.StateChangedEvent;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record DepositDropped(
  UUID publicId,
  @Nullable UUID exchangeId,
  String depositAddress,
  String transferId,
  String transactionHash,
  CryptoAmount amount,
  Instant droppedAt) implements StateChangedEvent {

  public static DepositDropped of(Deposit deposit) {
    return new DepositDropped(deposit.publicId(), deposit.exchangeId(), deposit.address(), deposit.transferId(),
      deposit.transactionHash(), deposit.amount(), deposit.statusHistory().getLast().changedAt().toInstant());
  }

  public String key() {
    return exchangeId != null ? exchangeId.toString() : depositAddress;
  }
}
