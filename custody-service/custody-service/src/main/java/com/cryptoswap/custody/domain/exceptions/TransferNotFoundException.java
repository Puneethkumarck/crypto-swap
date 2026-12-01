package com.cryptoswap.custody.domain.exceptions;

import java.util.UUID;

// A step of a transfer named one that is not recorded. A transfer is recorded before any step
// runs, so this is a fault of ours: answered as a sanitised 500, dead-lettered on a topic.
public class TransferNotFoundException extends InternalException {

  private TransferNotFoundException(String message) {
    super(message);
  }

  public static TransferNotFoundException of(UUID publicId) {
    return new TransferNotFoundException("No transfer %s is recorded".formatted(publicId));
  }
}
