package com.cryptoswap.exchange.infrastructure.workflow;

import java.util.Objects;

public record DepositDroppedSignal(String transferId) implements DepositReport {

  public DepositDroppedSignal {
    Objects.requireNonNull(transferId, "transferId");
  }
}
