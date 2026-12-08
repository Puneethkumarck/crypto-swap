package com.cryptoswap.exchange.domain.exceptions;

import org.jspecify.annotations.Nullable;

public class EmailRefusedException extends InternalException {

  private static final long serialVersionUID = 1L;

  private EmailRefusedException(String message) {
    super(message, null);
  }

  public static EmailRefusedException of(String vendor, int status, @Nullable Integer errorCode) {
    return new EmailRefusedException("%s refused a send with status %d and error code %s".formatted(vendor, status,
      errorCode));
  }

  public static EmailRefusedException reportedError(String vendor, int errorCode) {
    return new EmailRefusedException("%s refused a send with error code %d".formatted(vendor, errorCode));
  }
}
