package com.cryptoswap.compliance.client;

import com.cryptoswap.compliance.api.model.ApiError;
import org.jspecify.annotations.Nullable;

public class ComplianceServiceException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final int httpStatus;
  private final transient @Nullable ApiError error;

  public ComplianceServiceException(int httpStatus, @Nullable ApiError error) {
    super("compliance-service answered %d%s".formatted(httpStatus, error == null ? "" : " " + error.code()));
    this.httpStatus = httpStatus;
    this.error = error;
  }

  public ComplianceServiceException(String message, Throwable cause) {
    super(message, cause);
    this.httpStatus = 0;
    this.error = null;
  }

  public int httpStatus() {
    return httpStatus;
  }

  public @Nullable ApiError error() {
    return error;
  }
}
