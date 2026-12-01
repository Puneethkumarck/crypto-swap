package com.cryptoswap.exchange.client;

import com.cryptoswap.exchange.api.model.ApiError;

// exchange-service answered 503 with its Venue-unavailable code: no Estimate can be made now, and
// the caller may try again later (ADR-0019). It is not an ExchangeServiceException, so a catch
// written for failures not worth retrying does not swallow it.
public class VenueUnavailableException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  // exchange-service's code for an unavailable Venue, kept here as the client's own; exchange-service's
  // business tests check that the two agree.
  public static final String CODE = "CSW-EXC-0012";

  private final transient ApiError error;

  VenueUnavailableException(ApiError error, Throwable cause) {
    super("exchange-service reports the Venue unavailable", cause);
    this.error = error;
  }

  public ApiError error() {
    return error;
  }
}
