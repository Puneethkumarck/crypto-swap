package com.cryptoswap.exchange.domain.exchange.model.core;

// The checks of the amount received before the sweep: against the pair's minimum and maximum (#30), then the fresh
// Estimate against the original (#32). WITHIN_LIMITS: within them, both included, and not drifted, so the deposit is
// swept; OUTSIDE_LIMITS: outside them, so it is refunded; DRIFTED: within them, but the fresh Estimate is worse than
// the original beyond the threshold, so the Exchange waits in Awaiting Approval.
public enum AmountCheck {
  WITHIN_LIMITS, OUTSIDE_LIMITS, DRIFTED
}
