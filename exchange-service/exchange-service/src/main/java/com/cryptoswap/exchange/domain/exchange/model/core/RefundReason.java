package com.cryptoswap.exchange.domain.exchange.model.core;

public enum RefundReason {

  AMOUNT_OUTSIDE_LIMITS, ESTIMATE_DECLINED, APPROVAL_TIMED_OUT, REVIEW_REFUSED;

  public Exchange.Stage refundStage() {
    return this == ESTIMATE_DECLINED || this == APPROVAL_TIMED_OUT
      ? Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED
      : Exchange.Stage.REFUND_TRIGGERED;
  }
}
