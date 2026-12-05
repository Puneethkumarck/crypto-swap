package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;

// An idempotency key already names a request with a different payload (a creation, a Refund Address, a return, an
// operator's Refund Address); a
// key never means two requests (Architecture standard, idempotency keys).
public class IdempotencyException extends RuntimeException {

  private IdempotencyException(String message) {
    super(message);
  }

  public static IdempotencyException returnKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used for a different return".formatted(key));
  }

  public static IdempotencyException refundAddressKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used for a different Refund Address".formatted(key));
  }

  public static IdempotencyException actionLinkKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used to send a link elsewhere or for another reason".formatted(key));
  }

  public static IdempotencyException keyReused(IdempotencyKey key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used for a different request".formatted(key));
  }
}
