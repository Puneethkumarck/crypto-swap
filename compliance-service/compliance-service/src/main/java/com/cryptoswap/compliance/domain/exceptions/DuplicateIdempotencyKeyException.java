package com.cryptoswap.compliance.domain.exceptions;

import java.util.UUID;

// An entry is already on record under this Exchange and idempotency key: a concurrent request recorded it first, so
// this one must change nothing.
public final class DuplicateIdempotencyKeyException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private DuplicateIdempotencyKeyException(String message, Throwable cause) {
    super(message, cause);
  }

  public static DuplicateIdempotencyKeyException onRecord(UUID exchangeId, String idempotencyKey, Throwable cause) {
    return new DuplicateIdempotencyKeyException(
      "An entry is already on record for Exchange %s under idempotency key %s".formatted(exchangeId, idempotencyKey),
      cause);
  }
}
