package com.cryptoswap.venue.domain.quote;

public class VenueUnavailableException extends RuntimeException {

  public VenueUnavailableException(String message) {
    super(message);
  }

  public VenueUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
