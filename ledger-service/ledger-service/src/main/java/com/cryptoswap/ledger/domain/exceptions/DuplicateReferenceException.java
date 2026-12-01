package com.cryptoswap.ledger.domain.exceptions;

// Another transaction recorded a request with the same reference first. Tried again, the request is found and
// handled as a redelivery.
public class DuplicateReferenceException extends RuntimeException implements RetryableException {

  private static final long serialVersionUID = 1L;

  public DuplicateReferenceException(String reference, Throwable cause) {
    super("A request with reference %s was recorded concurrently".formatted(reference), cause);
  }
}
