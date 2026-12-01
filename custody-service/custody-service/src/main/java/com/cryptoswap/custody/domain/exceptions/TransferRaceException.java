package com.cryptoswap.custody.domain.exceptions;

import org.jspecify.annotations.Nullable;

// Another delivery of the same request recorded its transfer first, or holds its claim while it
// asks the custody vendor. Trying again finds the transfer, finished or free to claim.
public class TransferRaceException extends RuntimeException implements RetryableException {

  private TransferRaceException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static TransferRaceException referenceTaken(String idempotencyReference, Throwable cause) {
    return new TransferRaceException(
      "A transfer with reference %s was recorded concurrently".formatted(idempotencyReference), cause);
  }

  public static TransferRaceException inProgress(String idempotencyReference) {
    return new TransferRaceException(
      "Transfer %s is being sent by another delivery".formatted(idempotencyReference), null);
  }
}
