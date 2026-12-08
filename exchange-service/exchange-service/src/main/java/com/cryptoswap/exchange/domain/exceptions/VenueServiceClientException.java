package com.cryptoswap.exchange.domain.exceptions;

import org.jspecify.annotations.Nullable;

public class VenueServiceClientException extends InternalException {

  private VenueServiceClientException(String message, Throwable cause) {
    super(message, cause);
  }

  public static VenueServiceClientException refused(String query, int status, @Nullable String code,
    @Nullable String message, Throwable cause) {
    var answer = (code == null ? "" : " " + code) + (message == null ? "" : ": " + message);
    return new VenueServiceClientException("venue-service refused the %s with %d%s".formatted(query, status, answer),
      cause);
  }
}
