package com.cryptoswap.exchange.domain.exceptions;

import org.jspecify.annotations.Nullable;

// The email vendor refused a message for something of ours, such as its token or the sender (ADR-0019, ADR-0028); no
// later attempt passes until the configuration is fixed.
public class EmailRefusedException extends InternalException {

  private static final long serialVersionUID = 1L;

  public EmailRefusedException(String message, @Nullable Throwable cause) {
    super(message, cause);
  }
}
