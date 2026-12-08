package com.cryptoswap.venue.domain.exceptions;

public class SendNotTakenException extends RuntimeException implements RetryableException {

  private SendNotTakenException(String message, Throwable cause) {
    super(message, cause);
  }

  public static SendNotTakenException of(String withdrawOrderId, Throwable cause) {
    return new SendNotTakenException("The Venue did not take withdrawal %s".formatted(withdrawOrderId), cause);
  }
}
