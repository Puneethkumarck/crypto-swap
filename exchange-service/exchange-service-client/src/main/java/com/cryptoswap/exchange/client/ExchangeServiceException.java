package com.cryptoswap.exchange.client;

import com.cryptoswap.exchange.api.model.ApiError;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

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

  public int httpStatus() {
    return httpStatus;
  }

  public Optional<ApiError> error() {
    return Optional.ofNullable(error);
  }
}
