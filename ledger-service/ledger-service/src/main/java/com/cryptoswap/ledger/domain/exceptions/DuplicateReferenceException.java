package com.cryptoswap.ledger.domain.exceptions;

public class DuplicateReferenceException extends RuntimeException implements RetryableException {

  private static final long serialVersionUID = 1L;

  private DuplicateReferenceException(String message, Throwable cause) {
    super(message, cause);
  }

  public static DuplicateReferenceException of(String reference, Throwable cause) {
    return new DuplicateReferenceException(
      "A request with reference %s was recorded concurrently".formatted(reference), cause);
  }
}
