package com.cryptoswap.custody.domain.exceptions;

// Whether coins left custody is not known: the vendor took a send without confirming it with a
// transaction hash (a pending approval, a transfer still being signed), reports it replaced,
// answered a 4xx that does not say it was not sent, or refused a send after an earlier attempt;
// or a check here refuses a transfer whose send was attempted. The transfer stays in flight and
// the request is tried again, which asks the vendor about it before sending anything, and is at
// last dead-lettered for an operator.
public class TransferUnconfirmedException extends RuntimeException implements RetryableException {

  private TransferUnconfirmedException(String message) {
    super(message);
  }

  public static TransferUnconfirmedException of(String dedupeKey, String detail) {
    return new TransferUnconfirmedException(
      "The custody vendor has not confirmed transfer %s: %s".formatted(dedupeKey, detail));
  }
}
