package com.cryptoswap.venue.domain.exceptions;

import com.cryptoswap.venue.domain.depositwatch.model.events.WatchDeposit;

// An idempotent reference was used again for a different request. It never means two things, so
// the request is refused and not retried.
public class IdempotencyException extends RuntimeException {

  private IdempotencyException(String message) {
    super(message);
  }

  public static IdempotencyException referenceUsedForAnotherOrder(String idempotencyReference) {
    return new IdempotencyException(
      "Reference %s already names another Venue Order".formatted(idempotencyReference));
  }

  public static IdempotencyException referenceUsedForAnotherWithdrawal(String idempotencyReference) {
    return new IdempotencyException(
      "Reference %s already names another withdrawal".formatted(idempotencyReference));
  }

  public static IdempotencyException referenceUsedForAnotherDeposit(WatchDeposit request) {
    return new IdempotencyException(
      "Reference %s already watches another deposit; asked for exchangeId=%s asset=%s transactionHash=%s".formatted(
        request.idempotencyReference(), request.exchangeId(), request.asset(), request.transactionHash()));
  }
}
