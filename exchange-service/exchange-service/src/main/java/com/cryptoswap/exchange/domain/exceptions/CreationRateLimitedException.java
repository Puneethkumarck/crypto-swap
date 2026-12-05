package com.cryptoswap.exchange.domain.exceptions;

// Too many creation attempts came from one IP key within the rate limit's window (#46, ADR-0027).
public class CreationRateLimitedException extends RuntimeException {

  private CreationRateLimitedException(String message) {
    super(message);
  }

  public static CreationRateLimitedException tooManyAttempts() {
    return new CreationRateLimitedException(
      "Too many Exchanges were started from your connection recently; try again later");
  }
}
