package com.cryptoswap.venue.domain.exceptions;

// The Venue refused a request built from our own configuration (credentials, symbols). It is our
// fault, not the caller's, and trying again will not help, so it is not a VenueUnavailableException
// and answers a sanitised 500 (ADR-0019).
public class VenueRefusedException extends RuntimeException {

  private VenueRefusedException(String message, Throwable cause) {
    super(message, cause);
  }

  public static VenueRefusedException refused(String venue, int status, Throwable cause) {
    return new VenueRefusedException(
      "%s refused a request built from our configuration with %d".formatted(venue, status), cause);
  }
}
