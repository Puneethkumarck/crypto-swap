package com.cryptoswap.exchange.infrastructure.workflow;

import java.util.Objects;
import java.util.UUID;

public record ExtraDepositStart(UUID exchangeId, String transferId) {

  public ExtraDepositStart {
    Objects.requireNonNull(exchangeId, "exchangeId");
    Objects.requireNonNull(transferId, "transferId");
  }
}
