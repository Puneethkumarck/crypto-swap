package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;

public class CreationPauseStateMachineException extends RuntimeException implements RetryableException {

  public CreationPauseStateMachineException(CreationPause subject, CreationPause.Status target) {
    super("The creation pause of %s cannot move from %s to %s".formatted(subject.scope(), subject.getCurrentState(),
      target));
  }
}
