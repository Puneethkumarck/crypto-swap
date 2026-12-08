package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.common.model.Asset;
import java.math.BigDecimal;
import java.util.Objects;

public record DepositSignal(
  String transferId,
  String transactionHash,
  BigDecimal amount,
  Asset asset,
  int confirmations) implements DepositReport {

  public DepositSignal {
    Objects.requireNonNull(transferId, "transferId");
    Objects.requireNonNull(transactionHash, "transactionHash");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(asset, "asset");
  }

  boolean isNoNewerThan(DepositSignal earlier) {
    return transferId.equals(earlier.transferId) && confirmations <= earlier.confirmations;
  }
}
