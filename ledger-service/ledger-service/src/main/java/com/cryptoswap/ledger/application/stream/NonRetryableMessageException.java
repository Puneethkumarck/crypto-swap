package com.cryptoswap.ledger.application.stream;

import org.jspecify.annotations.Nullable;

// A message that can never be processed. Each Kafka binding lists it as not retryable, so the binder sends it to
// the dead-letter topic at once.
public class NonRetryableMessageException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public NonRetryableMessageException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }
}
