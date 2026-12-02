package com.cryptoswap.exchange.domain.exceptions;

// Another operator changed the same record at the same moment, and that change was kept; this one
// changed nothing and may be sent again.
public class ConcurrentChangeException extends RuntimeException {

  private ConcurrentChangeException(String message, Throwable cause) {
    super(message, cause);
  }

  public static ConcurrentChangeException ofCreationPause(String scopeReference, Throwable cause) {
    return new ConcurrentChangeException(
      "The creation pause of %s was changed at the same moment; send the change again".formatted(scopeReference),
      cause);
  }
}
