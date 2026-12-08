package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.ApiError;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public class VenueServiceException extends RuntimeException {

  private final int status;
  private final @Nullable ApiError error;

  private VenueServiceException(String message, int status, @Nullable ApiError error, @Nullable Throwable cause) {
    super(message, cause);
    this.status = status;
    this.error = error;
  }

  static VenueServiceException refused(int status, @Nullable ApiError error) {
    var message = "venue-service answered " + status + (error == null ? "" : " " + error.code());
    return new VenueServiceException(message, status, error, null);
  }

  static VenueServiceException unreachable(Throwable cause) {
    return new VenueServiceException("venue-service could not be reached", 0, null, cause);
  }

  static VenueServiceException without(String asked, int status, @Nullable Throwable cause) {
    return new VenueServiceException("venue-service answered " + status + " without a " + asked, status, null, cause);
  }

  public int status() {
    return status;
  }

  public Optional<ApiError> error() {
    return Optional.ofNullable(error);
  }
}
