package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;

public class WithdrawalStateMachineException extends RuntimeException implements RetryableException {

  public WithdrawalStateMachineException(Withdrawal subject, Withdrawal.Status target) {
    super("Withdrawal %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(), target));
  }
}
