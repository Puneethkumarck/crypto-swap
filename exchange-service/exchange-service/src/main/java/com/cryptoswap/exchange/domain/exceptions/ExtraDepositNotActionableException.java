package com.cryptoswap.exchange.domain.exceptions;

import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositOrderKind;

public class ExtraDepositNotActionableException extends RuntimeException {

  private ExtraDepositNotActionableException(String message) {
    super(message);
  }

  public static ExtraDepositNotActionableException of(ExtraDeposit deposit, ExtraDepositOrderKind kind) {
    return new ExtraDepositNotActionableException("Extra deposit %s takes no %s order in status %s"
      .formatted(deposit.publicId(), kind, deposit.getCurrentState()));
  }
}
