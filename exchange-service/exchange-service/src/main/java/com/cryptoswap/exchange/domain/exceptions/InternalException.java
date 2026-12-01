package com.cryptoswap.exchange.domain.exceptions;

// A failure that is ours or a downstream service's, never the caller's; it always answers a
// sanitised 500.
public abstract class InternalException extends RuntimeException {

  protected InternalException(String message, Throwable cause) {
    super(message, cause);
  }
}
