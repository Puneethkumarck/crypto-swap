package com.cryptoswap.exchange.domain.exchange.model.core;

public enum ApprovalAnswer {

  APPROVED, DECLINED, TIMED_OUT;

  public boolean isGuestAnswer() {
    return this != TIMED_OUT;
  }
}
