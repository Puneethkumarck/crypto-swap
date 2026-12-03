package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;

// An operator asked to return an unassigned deposit that cannot be returned now: it is not confirmed and recorded in
// the Ledger, it was dropped, or a return is in flight or done (409).
public class DepositNotReturnableException extends RuntimeException {

  private DepositNotReturnableException(String message) {
    super(message);
  }

  public static DepositNotReturnableException of(UnassignedDeposit deposit) {
    return new DepositNotReturnableException(deposit.droppedAt() == null
      ? "Unassigned deposit %s cannot be returned in status %s".formatted(deposit.publicId(), deposit.getCurrentState())
      : "Unassigned deposit %s cannot be returned: custody-service reported it dropped".formatted(deposit.publicId()));
  }
}
