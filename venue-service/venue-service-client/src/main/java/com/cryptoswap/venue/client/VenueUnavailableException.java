package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.ApiError;

// venue-service answered 503 with its Venue-unavailable code: the Venue gave no complete, current
// answer, and the caller may try again later (ADR-0019). It is not a VenueServiceException, so a
// catch written for failures not worth retrying does not swallow it.
public class VenueUnavailableException extends RuntimeException {

  // venue-service's code for an unavailable Venue, kept here as the client's own; venue-service's
  // business tests check that the two agree.
  public static final String CODE = "CSW-VEN-0003";

  private final ApiError error;

  VenueUnavailableException(ApiError error, Throwable cause) {
    super("venue-service reports the Venue unavailable", cause);
    this.error = error;
  }

  public ApiError error() {
    return error;
  }
}
