package com.cryptoswap.exchange.domain.exchange.model.core;

// The check of the amount received against the pair's minimum and maximum before the sweep (#30): within them, both
// included, the deposit is swept; outside them, it is refunded.
public enum AmountCheck {
  WITHIN_LIMITS, OUTSIDE_LIMITS
}
