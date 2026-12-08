package com.cryptoswap.exchange.domain.exceptions;

public class InvalidIdempotencyKeyException extends RuntimeException {

  private InvalidIdempotencyKeyException(String message) {
    super(message);
  }

  public static InvalidIdempotencyKeyException notRandom() {
    return new InvalidIdempotencyKeyException("The Idempotency-Key header must be a random (version 4) UUID");
  }

  public static InvalidIdempotencyKeyException notVisibleAscii() {
    return new InvalidIdempotencyKeyException("The Idempotency-Key header must be 3 to 36 visible ASCII characters");
  }
}
