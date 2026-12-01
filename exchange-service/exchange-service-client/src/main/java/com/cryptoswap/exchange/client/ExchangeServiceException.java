package com.cryptoswap.exchange.client;

import com.cryptoswap.exchange.api.model.ApiError;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

// exchange-service refused the call, failed, gave an answer that cannot be read, or could not be
// reached. A 503 with CSW-EXC-0012 means the Venue is unavailable and the call may be retried later.
public class ExchangeServiceException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final int httpStatus;
  private final transient @Nullable ApiError error;

  private ExchangeServiceException(String message, int httpStatus, @Nullable ApiError error,
    @Nullable Throwable cause) {
    super(message, cause);
    this.httpStatus = httpStatus;
    this.error = error;
  }

  static ExchangeServiceException refused(int httpStatus, @Nullable ApiError error, Throwable cause) {
    return new ExchangeServiceException("exchange-service answered %d%s".formatted(httpStatus,
      error == null ? "" : " " + error.code()), httpStatus, error, cause);
  }

  static ExchangeServiceException unreadableAnswer(int httpStatus, Throwable cause) {
    return new ExchangeServiceException("exchange-service answered %d with a body that cannot be read"
      .formatted(httpStatus), httpStatus, null, cause);
  }

  static ExchangeServiceException unreachable(Throwable cause) {
    return new ExchangeServiceException("exchange-service could not be reached", 0, null, cause);
  }

  // The HTTP status exchange-service answered with; 0 when it gave no answer.
  public int httpStatus() {
    return httpStatus;
  }

  // The error body of a refused call, when the answer carried one.
  public Optional<ApiError> error() {
    return Optional.ofNullable(error);
  }
}
