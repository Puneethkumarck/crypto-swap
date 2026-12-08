package com.cryptoswap.venue.domain.exceptions;

public class PlacementNotTakenException extends RuntimeException implements RetryableException {

  private PlacementNotTakenException(String message, Throwable cause) {
    super(message, cause);
  }

  public static PlacementNotTakenException of(String clientOrderId, Throwable cause) {
    return new PlacementNotTakenException("The Venue did not take order %s".formatted(clientOrderId), cause);
  }
}
