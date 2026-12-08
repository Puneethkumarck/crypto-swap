package com.cryptoswap.exchange.client;

import com.cryptoswap.exchange.api.model.ApiError;

public class VenueUnavailableException extends RuntimeException {

  private static final long serialVersionUID = 1L;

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
