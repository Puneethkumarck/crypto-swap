package com.cryptoswap.exchange.domain.exchange.model.core;

import org.jspecify.annotations.Nullable;

public record ExtraDepositStep(boolean settled, @Nullable ResultWait awaited) {

  public static final ExtraDepositStep SETTLED = new ExtraDepositStep(true, null);
  public static final ExtraDepositStep WAITING_FOR_A_CHANGE = new ExtraDepositStep(false, null);

  public ExtraDepositStep {
    if (settled && awaited != null) {
      throw new IllegalArgumentException("A settled extra deposit waits for nothing");
    }
  }

  public static ExtraDepositStep waitingFor(ResultWait awaited) {
    return new ExtraDepositStep(false, awaited);
  }
}
