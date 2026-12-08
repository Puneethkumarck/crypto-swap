package com.cryptoswap.venue.domain.exceptions;

public class VenueOrderUnsettledException extends RuntimeException implements RetryableException {

  private VenueOrderUnsettledException(String message, Throwable cause) {
    super(message, cause);
  }

  private VenueOrderUnsettledException(String message) {
    super(message);
  }

  public static VenueOrderUnsettledException of(String clientOrderId, Throwable cause) {
    return new VenueOrderUnsettledException(
      "The Venue has not settled order %s: %s".formatted(clientOrderId, cause.getMessage()), cause);
  }

  public static VenueOrderUnsettledException of(String clientOrderId, String detail) {
    return new VenueOrderUnsettledException("The Venue has not settled order %s: %s".formatted(clientOrderId, detail));
  }
}
