package com.cryptoswap.exchange.domain.exceptions;

public class CreationRateLimitedException extends RuntimeException {

  private CreationRateLimitedException(String message) {
    super(message);
  }

  public static CreationRateLimitedException tooManyAttempts() {
    return new CreationRateLimitedException(
      "Too many Exchanges were started from your connection recently; try again later");
  }
}
