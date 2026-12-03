package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;

// An unassigned deposit was asked for a status change its table does not list. Retryable, as the Architecture
// standard has it: a change that arrives out of order may be allowed once another lands.
public class UnassignedDepositStateMachineException extends RuntimeException implements RetryableException {

  public UnassignedDepositStateMachineException(UnassignedDeposit subject, UnassignedDeposit.Status target) {
    super("Unassigned deposit %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(),
      target));
  }
}
