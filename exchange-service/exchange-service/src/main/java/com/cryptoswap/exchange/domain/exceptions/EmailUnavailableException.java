package com.cryptoswap.exchange.domain.exceptions;

import org.jspecify.annotations.Nullable;

// The email vendor could not be reached, answered 5xx or 429, or gave an answer that cannot be read (ADR-0019,
// ADR-0028). A later attempt may pass.
public class EmailUnavailableException extends RuntimeException implements RetryableException {

  private static final long serialVersionUID = 1L;

  public EmailUnavailableException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }
}
