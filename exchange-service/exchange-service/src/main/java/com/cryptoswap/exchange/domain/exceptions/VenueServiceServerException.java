package com.cryptoswap.exchange.domain.exceptions;

// venue-service answered 5xx, did not answer in time, or could not be reached.
public class VenueServiceServerException extends InternalException implements RetryableException {

  private VenueServiceServerException(String message, Throwable cause) {
    super(message, cause);
  }

  public static VenueServiceServerException of(int status, Throwable cause) {
    return new VenueServiceServerException(status <= 0
      ? "venue-service gave no answer"
      : "venue-service answered %d".formatted(status), cause);
  }
}
