package com.cryptoswap.venue.domain.exceptions;

// The Venue answered with a server error, or not in time. A read that fails this way may be
// tried again.
public class VenueServerException extends VenueUnavailableException {

  private VenueServerException(String message, Throwable cause) {
    super(message, cause);
  }

  public static VenueServerException noAnswer(String venue, Throwable cause) {
    return new VenueServerException("%s did not answer".formatted(venue), cause);
  }
}
