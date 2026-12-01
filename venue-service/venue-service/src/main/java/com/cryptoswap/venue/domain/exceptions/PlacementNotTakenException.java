package com.cryptoswap.venue.domain.exceptions;

// The Venue did not take the placement: it limited us (429, 418) before reading the request. Nothing
// was placed by this attempt, so the order's first attempt may be forgotten and the request is tried
// again.
public class PlacementNotTakenException extends RuntimeException implements RetryableException {

  private PlacementNotTakenException(String message, Throwable cause) {
    super(message, cause);
  }

  public static PlacementNotTakenException of(String clientOrderId, Throwable cause) {
    return new PlacementNotTakenException("The Venue did not take order %s".formatted(clientOrderId), cause);
  }
}
