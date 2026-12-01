package com.cryptoswap.custody.domain.exceptions;

import java.util.UUID;

// A transfer was asked for a step its purpose does not have, such as holding a deposit for a
// transfer that returns none. A fault of ours, so it is not retryable.
public class TransferPurposeException extends InternalException {

  private TransferPurposeException(String message) {
    super(message);
  }

  public static TransferPurposeException returnsNoDeposit(UUID publicId) {
    return new TransferPurposeException("Transfer %s returns no deposit".formatted(publicId));
  }
}
