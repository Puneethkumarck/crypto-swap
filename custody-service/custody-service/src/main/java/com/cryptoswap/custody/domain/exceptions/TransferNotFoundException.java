package com.cryptoswap.custody.domain.exceptions;

import java.util.UUID;

public class TransferNotFoundException extends InternalException {

  private TransferNotFoundException(String message) {
    super(message);
  }

  public static TransferNotFoundException of(UUID publicId) {
    return new TransferNotFoundException("No transfer %s is recorded".formatted(publicId));
  }
}
