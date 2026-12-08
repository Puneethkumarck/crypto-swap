package com.cryptoswap.exchange.domain.exceptions;

import org.jspecify.annotations.Nullable;

public abstract class InternalException extends RuntimeException {

  protected InternalException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }
}
