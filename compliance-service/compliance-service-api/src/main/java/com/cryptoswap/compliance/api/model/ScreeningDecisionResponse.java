package com.cryptoswap.compliance.api.model;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ScreeningDecisionResponse(@Nullable UUID exchangeId, Decision decision,
  @Nullable UUID unassignedDepositId) {

  public ScreeningDecisionResponse(UUID exchangeId, Decision decision) {
    this(exchangeId, decision, null);
  }
}
