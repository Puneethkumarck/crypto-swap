package com.cryptoswap.venue.domain.exceptions;

// Whether or how a Venue Order filled is not known: the Venue was unavailable, refused our
// configuration, reported the order not yet final, or refused a placement an earlier attempt may
// have made. The order stays in flight and the request is tried again, which looks the order up
// before placing anything, and is at last dead-lettered for an operator.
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
