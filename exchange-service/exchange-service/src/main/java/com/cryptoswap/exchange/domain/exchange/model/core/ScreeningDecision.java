package com.cryptoswap.exchange.domain.exchange.model.core;

// What compliance-service's policy decided for a Recipient Address; exchange-service never sees the
// vendor's result.
public enum ScreeningDecision {
  PROCEED, HOLD, REFUSE
}
