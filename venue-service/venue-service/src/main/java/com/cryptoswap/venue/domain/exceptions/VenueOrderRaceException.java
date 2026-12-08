package com.cryptoswap.venue.domain.exceptions;

import org.jspecify.annotations.Nullable;

public class VenueOrderRaceException extends RuntimeException implements RetryableException {

  private VenueOrderRaceException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }

  public static VenueOrderRaceException referenceTaken(String idempotencyReference, Throwable cause) {
    return new VenueOrderRaceException(
      "A Venue Order with reference %s was recorded concurrently".formatted(idempotencyReference), cause);
  }

  public static VenueOrderRaceException inProgress(String idempotencyReference) {
    return new VenueOrderRaceException(
      "Venue Order %s is being placed by another delivery".formatted(idempotencyReference), null);
  }
}
