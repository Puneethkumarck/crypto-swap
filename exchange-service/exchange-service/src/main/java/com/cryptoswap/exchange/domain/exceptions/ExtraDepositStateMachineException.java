package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;

public class ExtraDepositStateMachineException extends RuntimeException implements RetryableException {

  public ExtraDepositStateMachineException(ExtraDeposit subject, ExtraDeposit.Status target) {
    super("Extra deposit %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(),
      target));
  }
}
