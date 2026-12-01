package com.cryptoswap.ledger.domain.exceptions;

// A request reuses the reference of an earlier, different request. It can never succeed, so it is not retried.
public class ReferenceReusedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ReferenceReusedException(String reference) {
    super("Reference %s was already used by a different Posting request".formatted(reference));
  }
}
