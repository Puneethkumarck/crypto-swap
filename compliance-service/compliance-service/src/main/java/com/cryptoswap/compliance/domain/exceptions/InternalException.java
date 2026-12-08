package com.cryptoswap.compliance.domain.exceptions;

public abstract class InternalException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  protected InternalException(String message, Throwable cause) {
    super(message, cause);
  }
}
