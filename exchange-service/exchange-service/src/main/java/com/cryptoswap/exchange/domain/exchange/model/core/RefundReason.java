package com.cryptoswap.exchange.domain.exchange.model.core;

// Why an Exchange cannot complete and its deposit is refunded to the Refund Address. AMOUNT_OUTSIDE_LIMITS: the
// amount received was below the pair's minimum or above its maximum on the fresh terms read before the sweep (#30).
// ESTIMATE_DECLINED: the Guest declined the new Estimate in Awaiting Approval; APPROVAL_TIMED_OUT: they did not answer
// it by the deadline (#32).
public enum RefundReason {

  AMOUNT_OUTSIDE_LIMITS, ESTIMATE_DECLINED, APPROVAL_TIMED_OUT;

  // The Stage the refund is in while it is in flight: in Failed for an amount outside the limits, and in Refund Pending
  // after Awaiting Approval (#3), so every Stage keeps one Status (ADR-0011).
  public Exchange.Stage refundStage() {
    return this == AMOUNT_OUTSIDE_LIMITS ? Exchange.Stage.REFUND_TRIGGERED : Exchange.Stage.UNAPPROVED_REFUND_TRIGGERED;
  }
}
