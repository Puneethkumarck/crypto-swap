package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record ExtraDepositReturn(
  int attempt,
  String idempotencyKey,
  String destinationAddress,
  CryptoAmount amount,
  CryptoAmount withheld,
  TransferState state,
  @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee) {

  public ExtraDepositReturn {
    Objects.requireNonNull(idempotencyKey, "idempotencyKey");
    Objects.requireNonNull(destinationAddress, "destinationAddress");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(withheld, "withheld");
    Objects.requireNonNull(state, "state");
    if (attempt < 1) {
      throw new IllegalArgumentException("A return's attempt starts at 1, got " + attempt);
    }
    if (amount.value().signum() <= 0) {
      throw new IllegalArgumentException("A return sends a positive amount, got " + amount);
    }
    if (withheld.value().signum() < 0 || withheld.asset() != amount.asset()) {
      throw new IllegalArgumentException("A return withholds nothing negative, in its own Asset, got " + withheld);
    }
  }

  ExtraDepositReturn settled(TransferResult result) {
    var settledState = result.outcome() == TransferOutcome.COMPLETED ? TransferState.COMPLETED : TransferState.FAILED;
    return new ExtraDepositReturn(attempt, idempotencyKey, destinationAddress, amount, withheld, settledState,
      result.transactionHash(), result.networkFee());
  }
}
