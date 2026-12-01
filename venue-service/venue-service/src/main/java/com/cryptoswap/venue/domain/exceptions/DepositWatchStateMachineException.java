package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;

// A deposit watch was asked for a transition its state machine does not declare. Retryable, as the
// Architecture standard has it: a change that arrives out of order may be allowed once another lands.
public class DepositWatchStateMachineException extends RuntimeException implements RetryableException {

  public DepositWatchStateMachineException(DepositWatch subject, DepositWatch.Status target) {
    super("Deposit watch %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(),
      target));
  }
}
