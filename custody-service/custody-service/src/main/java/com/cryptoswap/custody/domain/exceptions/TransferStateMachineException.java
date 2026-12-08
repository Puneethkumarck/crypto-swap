package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.transfer.model.core.Transfer;

public class TransferStateMachineException extends RuntimeException implements RetryableException {

  public TransferStateMachineException(Transfer subject, Transfer.Status target) {
    super("Transfer %s cannot move from %s to %s".formatted(subject.publicId(), subject.getCurrentState(), target));
  }
}
