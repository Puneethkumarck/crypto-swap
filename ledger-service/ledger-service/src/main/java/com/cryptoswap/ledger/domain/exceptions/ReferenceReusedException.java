package com.cryptoswap.ledger.domain.exceptions;

// A request reuses the reference of an earlier, different request. It can never succeed, so it is not retried.
public class ReferenceReusedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private ReferenceReusedException(String message) {
    super(message);
  }

  public static ReferenceReusedException of(String reference) {
    return new ReferenceReusedException(
      "Reference %s was already used by a different Posting request".formatted(reference));
  }
}
