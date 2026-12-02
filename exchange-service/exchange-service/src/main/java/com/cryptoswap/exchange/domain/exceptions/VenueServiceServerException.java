package com.cryptoswap.exchange.domain.exceptions;

// venue-service answered 5xx, did not answer in time, or could not be reached: an unavailable vendor
// the Guest may retry later (ADR-0019). It is not an InternalException, which always answers 500.
public class VenueServiceServerException extends RuntimeException implements RetryableException {

  private VenueServiceServerException(String message, Throwable cause) {
    super(message, cause);
  }

  public static VenueServiceServerException of(int status, Throwable cause) {
    return new VenueServiceServerException(status <= 0
      ? "venue-service gave no answer"
      : "venue-service answered %d".formatted(status), cause);
  }
}
