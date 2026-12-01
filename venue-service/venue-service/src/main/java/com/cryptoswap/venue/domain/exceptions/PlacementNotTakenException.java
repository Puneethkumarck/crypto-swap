package com.cryptoswap.venue.domain.exceptions;

// The Venue did not take the placement: it refused the request before executing it (a rate limit,
// our credentials or permissions refused, or a stale timestamp), or the request was never sent (no connection, or
// a failure before the placement call). Nothing was placed by this attempt, so the attempt is
// forgotten and the request is tried again.
public class PlacementNotTakenException extends RuntimeException implements RetryableException {

  private PlacementNotTakenException(String message, Throwable cause) {
    super(message, cause);
  }

  public static PlacementNotTakenException of(String clientOrderId, Throwable cause) {
    return new PlacementNotTakenException("The Venue did not take order %s".formatted(clientOrderId), cause);
  }
}
