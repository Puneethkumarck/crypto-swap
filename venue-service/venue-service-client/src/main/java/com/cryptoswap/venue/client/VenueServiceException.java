package com.cryptoswap.venue.client;

import com.cryptoswap.venue.api.model.ApiError;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

// venue-service refused the query, could not be reached, or gave an answer that is not what was asked. An
// unavailable Venue is not this exception but VenueUnavailableException, so a catch of this one never
// swallows a failure worth retrying.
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

  // An answer whose body is not the thing asked for, such as "quote" or "funding address".
  static VenueServiceException without(String asked, int status, @Nullable Throwable cause) {
    return new VenueServiceException("venue-service answered " + status + " without a " + asked, status, null, cause);
  }

  // The HTTP status, or 0 when venue-service gave no answer.
  public int status() {
    return status;
  }

  public Optional<ApiError> error() {
    return Optional.ofNullable(error);
  }
}
