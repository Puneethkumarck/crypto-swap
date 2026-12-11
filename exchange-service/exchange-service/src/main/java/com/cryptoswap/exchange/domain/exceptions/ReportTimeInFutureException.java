package com.cryptoswap.exchange.domain.exceptions;

import java.time.Instant;

public class ReportTimeInFutureException extends RuntimeException {

  private ReportTimeInFutureException(String message) {
    super(message);
  }

  public static ReportTimeInFutureException of(Instant madeAt) {
    return new ReportTimeInFutureException("The report cannot have been made at %s, which is in the future"
      .formatted(madeAt));
  }
}
