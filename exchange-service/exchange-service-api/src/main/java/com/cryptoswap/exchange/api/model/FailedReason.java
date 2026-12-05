package com.cryptoswap.exchange.api.model;

// Why an Exchange cannot complete and is refunded, as a Guest is told it. AMOUNT_OUTSIDE_LIMITS: the amount received
// was below the pair's minimum or above its maximum when it was checked, before the sweep (#30). ESTIMATE_DECLINED: the
// Guest declined the new Estimate in Awaiting Approval; APPROVAL_TIMED_OUT: they did not answer it in time (#32).
public enum FailedReason {
  AMOUNT_OUTSIDE_LIMITS, ESTIMATE_DECLINED, APPROVAL_TIMED_OUT
}
