package com.cryptoswap.exchange.domain.exchange.model.core;

// Why an Exchange cannot complete and its deposit is refunded to the Refund Address (#30). AMOUNT_OUTSIDE_LIMITS: the
// amount received was below the pair's minimum or above its maximum on the fresh terms read before the sweep.
public enum RefundReason {
  AMOUNT_OUTSIDE_LIMITS
}
