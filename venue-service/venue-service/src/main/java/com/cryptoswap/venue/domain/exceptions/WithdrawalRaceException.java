package com.cryptoswap.venue.domain.exceptions;

import org.jspecify.annotations.Nullable;

public class WithdrawalRaceException extends RuntimeException implements RetryableException {

  private WithdrawalRaceException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static WithdrawalRaceException referenceTaken(String idempotencyReference, Throwable cause) {
    return new WithdrawalRaceException(
      "A withdrawal with reference %s was recorded concurrently".formatted(idempotencyReference), cause);
  }

  public static WithdrawalRaceException inProgress(String idempotencyReference) {
    return new WithdrawalRaceException(
      "Withdrawal %s is claimed by another delivery".formatted(idempotencyReference), null);
  }
}
