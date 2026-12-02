package com.cryptoswap.venue.domain.exceptions;

import org.jspecify.annotations.Nullable;

// Another delivery of the same request recorded its withdrawal first, or holds its claim while it
// asks the Venue, or kept it after a send whose outcome is unknown. Trying again finds the withdrawal
// accepted, settled or free to claim.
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
