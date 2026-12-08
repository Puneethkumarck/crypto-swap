package com.cryptoswap.venue.domain.exceptions;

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
