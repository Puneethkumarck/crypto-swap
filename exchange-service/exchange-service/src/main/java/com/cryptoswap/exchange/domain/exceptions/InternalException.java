package com.cryptoswap.exchange.domain.exceptions;

import org.jspecify.annotations.Nullable;

// A failure that is ours or a downstream service's, never the caller's; it always answers a
// sanitised 500.
public abstract class InternalException extends RuntimeException {

  protected InternalException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }
}
