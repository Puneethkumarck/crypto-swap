package com.cryptoswap.exchange.api.model;

// Why an Exchange cannot complete and is refunded, as a Guest is told it (#30). AMOUNT_OUTSIDE_LIMITS: the amount
// received was below the pair's minimum or above its maximum when it was checked, before the sweep.
public enum FailedReason {
  AMOUNT_OUTSIDE_LIMITS
}
