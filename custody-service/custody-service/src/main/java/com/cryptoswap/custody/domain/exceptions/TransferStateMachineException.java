package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.transfer.model.core.Transfer;

// A transfer was asked for a transition its state machine does not declare. Retryable, as the
// Architecture standard has it: a change that arrives out of order may be allowed once another lands.
public class TransferStateMachineException extends RuntimeException implements RetryableException {

  public TransferStateMachineException(Transfer subject, Transfer.Status target) {
    super("Transfer %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(), target));
  }
}
