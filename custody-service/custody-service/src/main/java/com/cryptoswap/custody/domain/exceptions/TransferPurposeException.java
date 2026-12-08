package com.cryptoswap.custody.domain.exceptions;

import java.util.UUID;

public class TransferPurposeException extends InternalException {

  private TransferPurposeException(String message) {
    super(message);
  }

  public static TransferPurposeException returnsNoDeposit(UUID publicId) {
    return new TransferPurposeException("Transfer %s returns no deposit".formatted(publicId));
  }
}
