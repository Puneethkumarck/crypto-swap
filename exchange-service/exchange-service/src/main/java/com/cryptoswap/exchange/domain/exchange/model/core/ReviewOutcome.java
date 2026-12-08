package com.cryptoswap.exchange.domain.exchange.model.core;

public enum ReviewOutcome {

  RELEASE, REFUND;

  public Exchange.Stage stage() {
    return this == RELEASE ? Exchange.Stage.DEPOSIT_RELEASED : Exchange.Stage.DEPOSIT_REFUSED;
  }
}
