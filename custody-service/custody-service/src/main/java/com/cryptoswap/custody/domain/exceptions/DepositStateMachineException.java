package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.deposit.model.core.Deposit;

public class DepositStateMachineException extends RuntimeException implements RetryableException {

  public DepositStateMachineException(Deposit subject, Deposit.Status target) {
    super("Deposit %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(), target));
  }
}
