package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.ApiError;
import org.jspecify.annotations.Nullable;

// venue-service refused the query or could not be reached. An unavailable Venue is not this
// exception but QuoteResult.VenueUnavailable.
public class VenueServiceException extends RuntimeException {

  private final int status;
  private final @Nullable ApiError error;

  VenueServiceException(int status, @Nullable ApiError error) {
    super("venue-service answered " + status + (error == null ? "" : " " + error.code()));
    this.status = status;
    this.error = error;
  }

  VenueServiceException(String message, Throwable cause) {
    super(message, cause);
    this.status = 0;
    this.error = null;
  }

  // The HTTP status, or 0 when venue-service gave no answer.
  public int status() {
    return status;
  }

  public @Nullable ApiError error() {
    return error;
  }
}
