package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;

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
