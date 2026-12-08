package com.cryptoswap.venue.application.stream;

import org.jspecify.annotations.Nullable;

public class NonRetryableMessageException extends RuntimeException {

  public NonRetryableMessageException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }
}
