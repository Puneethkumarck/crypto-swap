package com.cryptoswap.ledger.client;

import com.cryptoswap.ledger.api.model.ApiError;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public class LedgerServiceException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final int httpStatus;
  private final transient @Nullable ApiError error;

  private LedgerServiceException(String message, int httpStatus, @Nullable ApiError error,
    @Nullable Throwable cause) {
    super(message, cause);
    this.httpStatus = httpStatus;
    this.error = error;
  }

  static LedgerServiceException refused(int httpStatus, @Nullable ApiError error, Throwable cause) {
    return new LedgerServiceException("ledger-service answered %d%s".formatted(httpStatus,
      error == null ? "" : " " + error.code()), httpStatus, error, cause);
  }

  static LedgerServiceException unreadableAnswer(int httpStatus, Throwable cause) {
    return new LedgerServiceException("ledger-service answered %d with a body that cannot be read"
      .formatted(httpStatus), httpStatus, null, cause);
  }

  static LedgerServiceException unreachable(Throwable cause) {
    return new LedgerServiceException("ledger-service could not be reached", 0, null, cause);
  }

  // The HTTP status ledger-service answered with; 0 when it gave no answer.
  public int httpStatus() {
    return httpStatus;
  }

  // The error body of a refused call, when the answer carried one.
  public Optional<ApiError> error() {
    return Optional.ofNullable(error);
  }
}
