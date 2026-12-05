package com.cryptoswap.exchange.domain.exceptions;

// The email vendor could not be reached, answered 5xx or 429, or gave an answer that cannot be read (ADR-0019,
// ADR-0028). A later attempt may pass. No vendor answer is ever its cause, since one can name the recipient.
public class EmailUnavailableException extends RuntimeException implements RetryableException {

  private static final long serialVersionUID = 1L;

  private EmailUnavailableException(String message) {
    super(message);
  }

  // No answer is status 0.
  public static EmailUnavailableException of(String vendor, int status) {
    return new EmailUnavailableException("%s is unavailable, status %d".formatted(vendor, Math.max(status, 0)));
  }

  public static EmailUnavailableException unusableAnswer(String vendor, String reason) {
    return new EmailUnavailableException("%s %s".formatted(vendor, reason));
  }
}
