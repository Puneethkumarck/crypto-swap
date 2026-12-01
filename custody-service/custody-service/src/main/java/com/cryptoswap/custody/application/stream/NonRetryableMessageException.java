package com.cryptoswap.custody.application.stream;

import org.jspecify.annotations.Nullable;

// A message that can never succeed. Each Kafka binding lists this type as not retryable, so the
// binder dead-letters the record at once.
public class NonRetryableMessageException extends RuntimeException {

  public NonRetryableMessageException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }
}
