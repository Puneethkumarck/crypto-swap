package com.cryptoswap.exchange.domain.exchange.model.core;

// The outcome of Awaiting Approval (#32): the Guest APPROVED the new Estimate or DECLINED it, or no answer came by the
// deadline (TIMED_OUT). Only the first two are a Guest's answer.
public enum ApprovalAnswer {

  APPROVED, DECLINED, TIMED_OUT;

  // Whether a Guest can give this answer, as opposed to the timeout recording it.
  public boolean isGuestAnswer() {
    return this != TIMED_OUT;
  }
}
