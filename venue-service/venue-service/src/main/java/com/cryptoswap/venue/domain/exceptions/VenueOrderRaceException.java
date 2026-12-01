package com.cryptoswap.venue.domain.exceptions;

import org.jspecify.annotations.Nullable;

// Another delivery of the same request recorded its Venue Order first, or holds its claim while it
// asks the Venue. Trying again finds the order, settled or free to claim.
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
