package com.cryptoswap.custody.domain.exceptions;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.UUID;

// The same idempotency key with a different payload; answered as 422.
public class IdempotencyException extends RuntimeException {

  private IdempotencyException(String message) {
    super(message);
  }

  public static IdempotencyException exchangeHoldsAnotherAsset(UUID exchangeId, Asset held, Asset requested) {
    return new IdempotencyException("Exchange %s already holds a Deposit Address for %s; it cannot be given one for %s"
      .formatted(exchangeId, held, requested));
  }

  public static IdempotencyException referenceUsedForAnotherTransfer(String idempotencyReference) {
    return new IdempotencyException(
      "Transfer reference %s was already used for another transfer".formatted(idempotencyReference));
  }
}
