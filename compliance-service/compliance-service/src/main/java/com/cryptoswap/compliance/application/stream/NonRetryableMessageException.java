package com.cryptoswap.compliance.application.stream;

import org.jspecify.annotations.Nullable;

// A message that no redelivery can fix: the error handler sends it to the dead-letter topic at once.
public class NonRetryableMessageException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public NonRetryableMessageException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }
}
