package com.cryptoswap.exchange.domain.exceptions;

// venue-service refused our quote query with a 4xx. The Architecture standard's error translation
// answers another service's 4xx with 400; the Guest's own input was checked before the query.
public class VenueServiceClientException extends RuntimeException {

  private VenueServiceClientException(String message, Throwable cause) {
    super(message, cause);
  }

  public static VenueServiceClientException refused(int status, Throwable cause) {
    return new VenueServiceClientException("venue-service refused the quote query with %d".formatted(status), cause);
  }
}
