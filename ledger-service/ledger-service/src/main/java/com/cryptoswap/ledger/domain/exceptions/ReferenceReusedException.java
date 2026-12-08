package com.cryptoswap.ledger.domain.exceptions;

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
