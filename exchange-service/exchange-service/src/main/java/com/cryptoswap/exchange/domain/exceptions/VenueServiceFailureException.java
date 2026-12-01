package com.cryptoswap.exchange.domain.exceptions;

// venue-service refused the query, could not be reached, or answered with something that is not a
// usable quote.
public class VenueServiceFailureException extends InternalException {

  private VenueServiceFailureException(String message, Throwable cause) {
    super(message, cause);
  }

  public static VenueServiceFailureException of(Throwable cause) {
    return new VenueServiceFailureException("venue-service gave no usable quote", cause);
  }
}
