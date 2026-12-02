package com.cryptoswap.exchange.domain.exceptions;

// A creation's Idempotency-Key is not a random (version 4) UUID (ADR-0012).
public class InvalidIdempotencyKeyException extends RuntimeException {

  private InvalidIdempotencyKeyException(String message) {
    super(message);
  }

  public static InvalidIdempotencyKeyException notRandom() {
    return new InvalidIdempotencyKeyException("The Idempotency-Key header must be a random (version 4) UUID");
  }
}
