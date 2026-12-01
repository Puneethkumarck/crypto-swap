package com.cryptoswap.compliance.application.controller.record.argumentresolver;

import com.cryptoswap.compliance.api.model.IdempotencyKey;

// An Idempotency-Key header that is not 3 to 36 visible ASCII characters; answered 400.
public class InvalidIdempotencyKeyException extends RuntimeException {

  InvalidIdempotencyKeyException() {
    super(IdempotencyKey.HEADER + " " + IdempotencyKey.MESSAGE);
  }
}
