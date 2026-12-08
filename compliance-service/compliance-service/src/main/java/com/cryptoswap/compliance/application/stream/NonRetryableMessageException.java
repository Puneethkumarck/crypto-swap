package com.cryptoswap.compliance.application.stream;

import org.jspecify.annotations.Nullable;

public class NonRetryableMessageException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public NonRetryableMessageException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }
}
