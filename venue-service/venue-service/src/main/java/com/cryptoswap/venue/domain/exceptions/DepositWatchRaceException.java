package com.cryptoswap.venue.domain.exceptions;

// Another delivery of the same request recorded its watch first. Trying again finds that watch.
public class DepositWatchRaceException extends RuntimeException implements RetryableException {

  private DepositWatchRaceException(String message, Throwable cause) {
    super(message, cause);
  }

  public static DepositWatchRaceException referenceTaken(String idempotencyReference, Throwable cause) {
    return new DepositWatchRaceException(
      "A watch with reference %s was recorded concurrently".formatted(idempotencyReference), cause);
  }
}
