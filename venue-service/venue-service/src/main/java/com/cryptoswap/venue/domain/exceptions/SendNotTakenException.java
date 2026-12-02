package com.cryptoswap.venue.domain.exceptions;

// The Venue did not take a withdrawal's send: it refused the request before acting on it (a rate
// limit, our credentials or permissions refused, or a stale timestamp), or the request was never
// sent (no connection). Nothing was sent by this attempt, so the request is tried again.
public class SendNotTakenException extends RuntimeException implements RetryableException {

  private SendNotTakenException(String message, Throwable cause) {
    super(message, cause);
  }

  public static SendNotTakenException of(String withdrawOrderId, Throwable cause) {
    return new SendNotTakenException("The Venue did not take withdrawal %s".formatted(withdrawOrderId), cause);
  }
}
