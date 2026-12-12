package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.exchange.model.core.IdempotencyKey;

public class IdempotencyException extends RuntimeException {

  private IdempotencyException(String message) {
    super(message);
  }

  public static IdempotencyException returnKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used for a different return".formatted(key));
  }

  public static IdempotencyException extraDepositKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used for a different order on this extra deposit".formatted(key));
  }

  public static IdempotencyException postingRetryKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used for a different Posting retry".formatted(key));
  }

  public static IdempotencyException writeOffKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used for a different write-off order".formatted(key));
  }

  public static IdempotencyException refundAddressKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used for a different Refund Address".formatted(key));
  }

  public static IdempotencyException actionLinkKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used to send a link elsewhere or for another reason".formatted(key));
  }

  public static IdempotencyException reviewKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used for a different review decision".formatted(key));
  }

  public static IdempotencyException heldRefundAddressKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used for a different decision on a held Refund Address".formatted(key));
  }

  public static IdempotencyException recoveryKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used for a different recovery order".formatted(key));
  }

  public static IdempotencyException complianceKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used in compliance-service for a different request".formatted(key));
  }

  public static IdempotencyException operatorActionKeyReused(String key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used for a different request".formatted(key));
  }

  public static IdempotencyException keyReused(IdempotencyKey key) {
    return new IdempotencyException(
      "The Idempotency-Key %s was already used for a different request".formatted(key));
  }
}
