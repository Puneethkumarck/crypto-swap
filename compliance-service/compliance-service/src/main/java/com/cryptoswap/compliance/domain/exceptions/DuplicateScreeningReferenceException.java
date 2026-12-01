package com.cryptoswap.compliance.domain.exceptions;

// A screening is already on record under this idempotent reference: another delivery of the same request recorded
// it first, so this one must change nothing.
public final class DuplicateScreeningReferenceException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private DuplicateScreeningReferenceException(String message, Throwable cause) {
    super(message, cause);
  }

  public static DuplicateScreeningReferenceException onRecord(String reference, Throwable cause) {
    return new DuplicateScreeningReferenceException(
      "A screening is already on record under reference %s".formatted(reference), cause);
  }
}
