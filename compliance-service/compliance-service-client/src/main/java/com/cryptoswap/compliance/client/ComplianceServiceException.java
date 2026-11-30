package com.cryptoswap.compliance.client;

import com.cryptoswap.compliance.api.model.ApiError;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public class ComplianceServiceException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final int httpStatus;
  private final transient @Nullable ApiError error;

  private ComplianceServiceException(String message, int httpStatus, @Nullable ApiError error,
    @Nullable Throwable cause) {
    super(message, cause);
    this.httpStatus = httpStatus;
    this.error = error;
  }

  static ComplianceServiceException refused(int httpStatus, @Nullable ApiError error, Throwable cause) {
    return new ComplianceServiceException("compliance-service answered %d%s".formatted(httpStatus,
      error == null ? "" : " " + error.code()), httpStatus, error, cause);
  }

  static ComplianceServiceException unreadableAnswer(int httpStatus, Throwable cause) {
    return new ComplianceServiceException("compliance-service answered %d with a body that cannot be read"
      .formatted(httpStatus), httpStatus, null, cause);
  }

  static ComplianceServiceException unreachable(Throwable cause) {
    return new ComplianceServiceException("compliance-service could not be reached", 0, null, cause);
  }

  // The HTTP status compliance-service answered with; 0 when it gave no answer.
  public int httpStatus() {
    return httpStatus;
  }

  // The error body of a refused call, when the answer carried one.
  public Optional<ApiError> error() {
    return Optional.ofNullable(error);
  }
}
