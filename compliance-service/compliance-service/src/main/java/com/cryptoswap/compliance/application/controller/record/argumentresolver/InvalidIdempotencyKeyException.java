package com.cryptoswap.compliance.application.controller.record.argumentresolver;

import com.cryptoswap.compliance.api.model.IdempotencyKey;

// An Idempotency-Key header that is not 3 to 36 visible ASCII characters; answered 400.
public final class InvalidIdempotencyKeyException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private InvalidIdempotencyKeyException(String message) {
    super(message);
  }

  public static InvalidIdempotencyKeyException ofHeader() {
    return new InvalidIdempotencyKeyException(IdempotencyKey.HEADER + " " + IdempotencyKey.MESSAGE);
  }
}
