package com.cryptoswap.venue.domain.exceptions;

public class DepositWatchRaceException extends RuntimeException implements RetryableException {

  private DepositWatchRaceException(String message, Throwable cause) {
    super(message, cause);
  }

  public static DepositWatchRaceException referenceTaken(String idempotencyReference, Throwable cause) {
    return new DepositWatchRaceException(
      "A watch with reference %s was recorded concurrently".formatted(idempotencyReference), cause);
  }
}
