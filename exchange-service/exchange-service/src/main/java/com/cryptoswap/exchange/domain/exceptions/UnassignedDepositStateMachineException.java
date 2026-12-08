package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;

public class UnassignedDepositStateMachineException extends RuntimeException implements RetryableException {

  public UnassignedDepositStateMachineException(UnassignedDeposit subject, UnassignedDeposit.Status target) {
    super("Unassigned deposit %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(),
      target));
  }
}
