package com.cryptoswap.venue.domain.exceptions;

// Whether the Venue took a withdrawal is not known: the Venue was unavailable, gave an answer that
// says neither, refused a resend, or its history cannot be relied on to show every attempt. The
// withdrawal stays in flight and the request is tried again, which looks the withdrawal up before
// any send, and is at last dead-lettered for an operator.
public class WithdrawalUnsettledException extends RuntimeException implements RetryableException {

  private static final String MESSAGE = "The Venue has not settled withdrawal %s: %s";

  private WithdrawalUnsettledException(String message, Throwable cause) {
    super(message, cause);
  }

  private WithdrawalUnsettledException(String message) {
    super(message);
  }

  public static WithdrawalUnsettledException of(String withdrawOrderId, Throwable cause) {
    return new WithdrawalUnsettledException(MESSAGE.formatted(withdrawOrderId, cause.getMessage()), cause);
  }

  public static WithdrawalUnsettledException of(String withdrawOrderId, String detail) {
    return new WithdrawalUnsettledException(MESSAGE.formatted(withdrawOrderId, detail));
  }
}
