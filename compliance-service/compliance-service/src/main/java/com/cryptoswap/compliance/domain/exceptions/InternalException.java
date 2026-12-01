package com.cryptoswap.compliance.domain.exceptions;

// A failure that is the service's own fault, never the caller's; always answered with a sanitised 500.
public abstract class InternalException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  protected InternalException(String message, Throwable cause) {
    super(message, cause);
  }
}
