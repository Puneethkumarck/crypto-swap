package com.cryptoswap.custody.domain.exceptions;

// The custody vendor took a send but did not confirm it with a transaction hash (a pending
// approval, a transfer still being signed). The send may happen, so the transfer stays in flight
// and the request is tried again, which asks the vendor about it before sending anything.
public class TransferUnconfirmedException extends RuntimeException implements RetryableException {

  private TransferUnconfirmedException(String message) {
    super(message);
  }

  public static TransferUnconfirmedException of(String dedupeKey, String detail) {
    return new TransferUnconfirmedException(
      "The custody vendor has not confirmed transfer %s: %s".formatted(dedupeKey, detail));
  }
}
