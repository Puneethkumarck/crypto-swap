package com.cryptoswap.exchange.domain.exchange.model.core;

public enum RefundReason {

  AMOUNT_OUTSIDE_LIMITS, ESTIMATE_DECLINED, APPROVAL_TIMED_OUT;

  public Exchange.Stage refundStage() {
    return this == AMOUNT_OUTSIDE_LIMITS ? Exchange.Stage.REFUND_TRIGGERED : Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED;
  }
}
