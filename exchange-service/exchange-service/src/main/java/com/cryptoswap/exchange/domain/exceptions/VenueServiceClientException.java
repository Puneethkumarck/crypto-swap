package com.cryptoswap.exchange.domain.exceptions;

// venue-service refused our quote query with a 4xx. The Guest's request was checked before the
// query, so the query was ours to get right: a sanitised 500, never the Guest's 400.
public class VenueServiceClientException extends InternalException {

  private VenueServiceClientException(String message, Throwable cause) {
    super(message, cause);
  }

  public static VenueServiceClientException refused(int status, Throwable cause) {
    return new VenueServiceClientException("venue-service refused the quote query with %d".formatted(status), cause);
  }
}
