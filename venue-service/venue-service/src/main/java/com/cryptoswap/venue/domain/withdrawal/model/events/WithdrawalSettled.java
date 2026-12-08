package com.cryptoswap.venue.domain.withdrawal.model.events;

import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.statemachine.StateChangedEvent;
import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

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

  public static WithdrawalSettled of(Withdrawal withdrawal) {
    return new WithdrawalSettled(withdrawal.publicId(), withdrawal.exchangeId(), withdrawal.idempotencyReference(),
      withdrawal.amount(), withdrawal.address(),
      withdrawal.getCurrentState() == Withdrawal.Status.CONFIRMATION_COMPLETED, withdrawal.venueWithdrawalReference(),
      withdrawal.transactionHash(), withdrawal.fee(), withdrawal.failureReason(),
      Objects.requireNonNull(withdrawal.settledAt(), "a settled withdrawal has its time"));
  }
}
