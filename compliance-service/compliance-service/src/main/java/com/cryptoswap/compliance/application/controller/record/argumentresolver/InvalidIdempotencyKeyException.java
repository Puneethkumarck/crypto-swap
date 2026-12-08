package com.cryptoswap.compliance.application.controller.record.argumentresolver;

import com.cryptoswap.compliance.api.model.IdempotencyKey;

public final class InvalidIdempotencyKeyException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private InvalidIdempotencyKeyException(String message) {
    super(message);
  }

  public static InvalidIdempotencyKeyException ofHeader() {
    return new InvalidIdempotencyKeyException(IdempotencyKey.HEADER + " " + IdempotencyKey.MESSAGE);
  }
}
