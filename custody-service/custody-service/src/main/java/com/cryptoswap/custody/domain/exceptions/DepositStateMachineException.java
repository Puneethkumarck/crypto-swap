package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.deposit.model.core.Deposit;

// A deposit was asked for a transition its state machine does not declare. Retryable, as the
// Architecture standard has it: a change that arrives out of order may be allowed once another lands.
public class DepositStateMachineException extends RuntimeException implements RetryableException {

  public DepositStateMachineException(Deposit subject, Deposit.Status target) {
    super("Deposit %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(), target));
  }
}
