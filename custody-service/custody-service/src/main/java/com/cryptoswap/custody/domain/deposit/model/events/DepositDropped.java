package com.cryptoswap.custody.domain.deposit.model.events;

import com.cryptoswap.custody.domain.common.model.CryptoAmount;
import com.cryptoswap.custody.domain.deposit.model.core.Deposit;
import com.cryptoswap.custody.domain.statemachine.StateChangedEvent;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A notified deposit the vendor now reports removed, failed or replaced (#76). publicId is the
// deposit's, which stays in custody-service. Keyed as the deposit's notifications were: by the
// Exchange ID, or by the Deposit Address when there is none (ADR-0014).
public record DepositDropped(
  UUID publicId,
  @Nullable UUID exchangeId,
  String depositAddress,
  String transferId,
  String transactionHash,
  CryptoAmount amount,
  Instant droppedAt) implements StateChangedEvent {

  // The action of the drop, built from the dropped deposit.
  public static DepositDropped of(Deposit deposit) {
    return new DepositDropped(deposit.publicId(), deposit.exchangeId(), deposit.address(), deposit.transferId(),
      deposit.transactionHash(), deposit.amount(), deposit.statusHistory().getLast().changedAt().toInstant());
  }

  public String key() {
    return exchangeId != null ? exchangeId.toString() : depositAddress;
  }
}
