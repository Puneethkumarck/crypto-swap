package com.cryptoswap.venue.domain.exceptions;

public class VenueRefusedException extends RuntimeException {

  private VenueRefusedException(String message, Throwable cause) {
    super(message, cause);
  }

  public static VenueRefusedException refused(String venue, int status, Throwable cause) {
    return new VenueRefusedException(
      "%s refused a request built from our configuration with %d".formatted(venue, status), cause);
  }
}
