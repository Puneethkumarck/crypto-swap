package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.withdrawal.model.core.Withdrawal;

// A withdrawal was asked for a transition its state machine does not declare. Retryable, as the
// Architecture standard has it: a change that arrives out of order may be allowed once another lands.
public class WithdrawalStateMachineException extends RuntimeException implements RetryableException {

  public WithdrawalStateMachineException(Withdrawal subject, Withdrawal.Status target) {
    super("Withdrawal %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(), target));
  }
}
