package com.cryptoswap.exchange.infrastructure.workflow;

import java.util.Objects;

// custody-service's drop of a deposit's transfer, as the Exchange Workflow receives it in a signal (#76).
public record DepositDroppedSignal(String transferId) implements DepositReport {

  public DepositDroppedSignal {
    Objects.requireNonNull(transferId, "transferId");
  }
}
