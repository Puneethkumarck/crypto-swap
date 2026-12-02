package com.cryptoswap.exchange.infrastructure.workflow;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import com.cryptoswap.exchange.domain.exchange.model.core.SeenDeposit;
import java.math.BigDecimal;
import java.util.Objects;

// A deposit custody-service reported, as the Exchange Workflow receives it in a signal (ADR-0024): plain values,
// so Temporal's data converter writes it to the Workflow's history as they are.
public record DepositSignal(
  String transferId,
  String transactionHash,
  BigDecimal amount,
  Asset asset,
  int confirmations) {

  public DepositSignal {
    Objects.requireNonNull(transferId, "transferId");
    Objects.requireNonNull(transactionHash, "transactionHash");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(asset, "asset");
  }

  public static DepositSignal of(SeenDeposit deposit) {
    return new DepositSignal(deposit.transferId(), deposit.transactionHash(), deposit.amount().value(),
      deposit.amount().asset(), deposit.confirmations());
  }

  public SeenDeposit toSeenDeposit() {
    return new SeenDeposit(transferId, transactionHash, new CryptoAmount(amount, asset), confirmations);
  }

  // Whether this reports the same transfer as an earlier signal with no more confirmations: a redelivered or
  // stale report, which the Workflow does not apply again.
  boolean isNoNewerThan(DepositSignal earlier) {
    return transferId.equals(earlier.transferId) && confirmations <= earlier.confirmations;
  }
}
