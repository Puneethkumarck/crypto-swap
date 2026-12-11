package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record HoldingMove(
  String reference,
  int attempt,
  CryptoAmount amount,
  CryptoAmount withheld,
  TransferState state,
  @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee) {

  public HoldingMove {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(withheld, "withheld");
    Objects.requireNonNull(state, "state");
    if (attempt < 1) {
      throw new IllegalArgumentException("A move's attempt is 1 or more, got " + attempt);
    }
    if (amount.value().signum() <= 0) {
      throw new IllegalArgumentException("A move has a positive amount, got " + amount);
    }
    if (withheld.value().signum() < 0 || withheld.asset() != amount.asset()) {
      throw new IllegalArgumentException("A move withholds a non-negative amount in %s, got %s"
        .formatted(amount.asset(), withheld));
    }
    if (state == TransferState.COMPLETED && transactionHash == null) {
      throw new IllegalArgumentException("A completed move has a transaction hash");
    }
  }

  public static HoldingMove requested(String reference, CryptoAmount amount, CryptoAmount withheld) {
    return requested(reference, 1, amount, withheld);
  }

  public static HoldingMove requested(String reference, int attempt, CryptoAmount amount, CryptoAmount withheld) {
    return new HoldingMove(reference, attempt, amount, withheld, TransferState.REQUESTED, null, null);
  }

  public HoldingMove settled(TransferResult result) {
    var settled = result.outcome() == TransferOutcome.COMPLETED ? TransferState.COMPLETED : TransferState.FAILED;
    return new HoldingMove(reference, attempt, amount, withheld, settled, result.transactionHash(),
      result.networkFee());
  }
}
