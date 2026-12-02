package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.creationpause.model.core.CreationPause;

// A creation pause was asked for a status change its table does not list, such as pausing what is
// already paused. Retryable, as the Architecture standard has it.
public class CreationPauseStateMachineException extends RuntimeException implements RetryableException {

  public CreationPauseStateMachineException(CreationPause subject, CreationPause.Status target) {
    super("The creation pause of %s cannot move from %s to %s".formatted(subject.scope(), subject.getCurrentState(),
      target));
  }
}
