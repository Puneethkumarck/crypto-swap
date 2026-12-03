package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.common.model.Asset;
import java.math.BigDecimal;
import java.util.Objects;

// A deposit custody-service reported, as the Exchange Workflow receives it in a signal (ADR-0024): plain values,
// so Temporal's data converter writes it to the Workflow's history as they are. DepositSignalMapper maps it.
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

  // Whether this reports the same transfer as an earlier signal with no more confirmations: a redelivered or
  // stale report, which the Workflow does not apply again.
  boolean isNoNewerThan(DepositSignal earlier) {
    return transferId.equals(earlier.transferId) && confirmations <= earlier.confirmations;
  }
}
