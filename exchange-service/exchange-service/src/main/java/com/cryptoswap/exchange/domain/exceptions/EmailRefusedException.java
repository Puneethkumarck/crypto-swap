package com.cryptoswap.exchange.domain.exceptions;

import org.jspecify.annotations.Nullable;

// The email vendor refused a message for something of ours, such as its token or the sender (ADR-0019, ADR-0028); no
// later attempt passes until the configuration is fixed. No vendor answer is ever its cause, since one can name the
// recipient.
public class EmailRefusedException extends InternalException {

  private static final long serialVersionUID = 1L;

  private EmailRefusedException(String message) {
    super(message, null);
  }

  public static EmailRefusedException of(String vendor, int status, @Nullable Integer errorCode) {
    return new EmailRefusedException("%s refused a send with status %d and error code %s".formatted(vendor, status,
      errorCode));
  }

  // An answer of 200 that reports an error.
  public static EmailRefusedException reportedError(String vendor, int errorCode) {
    return new EmailRefusedException("%s refused a send with error code %d".formatted(vendor, errorCode));
  }
}
