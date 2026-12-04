package com.cryptoswap.exchange.domain.exceptions;

import org.jspecify.annotations.Nullable;

// venue-service refused our query (a quote, a funding address) with a 4xx. What we send was checked before the
// query, so a refusal is our bug and answers a sanitised 500 (ADR-0019). The message carries venue-service's
// answer for the ERROR log; no answer to the Guest repeats it.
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
