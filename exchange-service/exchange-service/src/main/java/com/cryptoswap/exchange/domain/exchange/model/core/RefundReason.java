package com.cryptoswap.exchange.domain.exchange.model.core;

public enum RefundReason {

  AMOUNT_OUTSIDE_LIMITS, ESTIMATE_DECLINED, APPROVAL_TIMED_OUT, REVIEW_REFUSED, EXCHANGE_FAILED;

  public Exchange.Stage refundStage() {
    return switch (this) {
      case ESTIMATE_DECLINED, APPROVAL_TIMED_OUT -> Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED;
      case AMOUNT_OUTSIDE_LIMITS, REVIEW_REFUSED, EXCHANGE_FAILED -> Exchange.Stage.REFUND_TRIGGERED;
    };
  }
}
