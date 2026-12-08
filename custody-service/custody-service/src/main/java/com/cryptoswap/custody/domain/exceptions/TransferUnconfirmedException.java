package com.cryptoswap.custody.domain.exceptions;

public class TransferUnconfirmedException extends RuntimeException implements RetryableException {

  private TransferUnconfirmedException(String message) {
    super(message);
  }

  public static TransferUnconfirmedException of(String dedupeKey, String detail) {
    return new TransferUnconfirmedException(
      "The custody vendor has not confirmed transfer %s: %s".formatted(dedupeKey, detail));
  }
}
