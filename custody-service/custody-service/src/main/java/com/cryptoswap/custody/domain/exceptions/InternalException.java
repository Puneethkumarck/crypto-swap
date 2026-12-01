package com.cryptoswap.custody.domain.exceptions;

// Always answered as a sanitised 500: the message never reaches the caller.
public abstract class InternalException extends RuntimeException {

  protected InternalException(String message) {
    super(message);
  }

  protected InternalException(String message, Throwable cause) {
    super(message, cause);
  }
}
