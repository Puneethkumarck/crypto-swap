package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.ApiError;

public class VenueUnavailableException extends RuntimeException {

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
