package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.writeoff.model.core.WriteOff;

public class WriteOffStateMachineException extends RuntimeException implements RetryableException {

  public WriteOffStateMachineException(WriteOff subject, WriteOff.Status target) {
    super("Write-off %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(), target));
  }
}
