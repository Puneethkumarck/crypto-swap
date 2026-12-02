package com.cryptoswap.compliance.domain.exceptions;

import java.util.UUID;

// The same idempotency key with a different payload; answered as 422 (Architecture standard), and nothing is
// recorded.
public final class IdempotencyException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private IdempotencyException(String message) {
    super(message);
  }

  public static IdempotencyException keyUsedForAnotherReviewDecision(UUID exchangeId, String idempotencyKey) {
    return new IdempotencyException("Idempotency key %s of Exchange %s is on record for another review decision"
      .formatted(idempotencyKey, exchangeId));
  }

  public static IdempotencyException keyUsedForAnotherKycDocument(UUID exchangeId, String idempotencyKey) {
    return new IdempotencyException("Idempotency key %s of Exchange %s is on record for another KYC document link"
      .formatted(idempotencyKey, exchangeId));
  }
}
