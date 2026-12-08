package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.depositwatch.model.core.DepositWatch;

public class DepositWatchStateMachineException extends RuntimeException implements RetryableException {

  public DepositWatchStateMachineException(DepositWatch subject, DepositWatch.Status target) {
    super("Deposit watch %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(),
      target));
  }
}
