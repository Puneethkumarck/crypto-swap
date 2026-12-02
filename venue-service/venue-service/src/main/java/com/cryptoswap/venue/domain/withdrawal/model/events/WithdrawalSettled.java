package com.cryptoswap.venue.domain.withdrawal.model.events;

import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

// A withdrawal settled; publicId is the withdrawal's. completed: the Venue reports it confirmed,
// with the transaction hash and the fee. Otherwise the Venue refused it or reports it failed, and
// failureReason says why.
public record WithdrawalSettled(
  UUID publicId,
  UUID exchangeId,
  String idempotencyReference,
  CryptoAmount amount,
  String address,
  boolean completed,
  @Nullable String venueWithdrawalReference,
  @Nullable String transactionHash,
  @Nullable CryptoAmount fee,
  @Nullable String failureReason,
  Instant settledAt) implements StateChangedEvent {

  // The action of the three settling transitions, built from the settled withdrawal.
  public static WithdrawalSettled of(Withdrawal withdrawal) {
    return new WithdrawalSettled(withdrawal.publicId(), withdrawal.exchangeId(), withdrawal.idempotencyReference(),
      withdrawal.amount(), withdrawal.address(),
      withdrawal.getCurrentState() == Withdrawal.Status.CONFIRMATION_COMPLETED, withdrawal.venueWithdrawalReference(),
      withdrawal.transactionHash(), withdrawal.fee(), withdrawal.failureReason(),
      Objects.requireNonNull(withdrawal.settledAt(), "a settled withdrawal has its time"));
  }
}
