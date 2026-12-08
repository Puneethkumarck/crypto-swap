package com.cryptoswap.exchange.domain.exceptions;

public class EmailUnavailableException extends RuntimeException implements RetryableException {

  private static final long serialVersionUID = 1L;

  private EmailUnavailableException(String message) {
    super(message);
  }

  public static EmailUnavailableException of(String vendor, int status) {
    return new EmailUnavailableException("%s is unavailable, status %d".formatted(vendor, Math.max(status, 0)));
  }

  public static EmailUnavailableException unusableAnswer(String vendor, String reason) {
    return new EmailUnavailableException("%s %s".formatted(vendor, reason));
  }
}
