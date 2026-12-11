package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record ExtraDepositHoldingTransfer(
  int attempt,
  @Nullable String destinationAddress,
  CryptoAmount amount,
  CryptoAmount withheld,
  TransferState state,
  @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee) {

  public ExtraDepositHoldingTransfer {
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(withheld, "withheld");
    Objects.requireNonNull(state, "state");
    if (attempt < 1) {
      throw new IllegalArgumentException("A holding transfer's attempt starts at 1, got " + attempt);
    }
    if (amount.value().signum() <= 0) {
      throw new IllegalArgumentException("A holding transfer sends a positive amount, got " + amount);
    }
    if (withheld.value().signum() < 0 || withheld.asset() != amount.asset()) {
      throw new IllegalArgumentException("A holding transfer withholds nothing negative, in its own Asset, got "
        + withheld);
    }
  }

  public static ExtraDepositHoldingTransfer requested(int attempt, @Nullable String destinationAddress,
    CryptoAmount amount, CryptoAmount withheld) {
    return new ExtraDepositHoldingTransfer(attempt, destinationAddress, amount, withheld, TransferState.REQUESTED,
      null, null);
  }

  ExtraDepositHoldingTransfer settled(TransferResult result) {
    var settledState = result.outcome() == TransferOutcome.COMPLETED ? TransferState.COMPLETED : TransferState.FAILED;
    return new ExtraDepositHoldingTransfer(attempt, destinationAddress, amount, withheld, settledState,
      result.transactionHash(), result.networkFee());
  }
}
