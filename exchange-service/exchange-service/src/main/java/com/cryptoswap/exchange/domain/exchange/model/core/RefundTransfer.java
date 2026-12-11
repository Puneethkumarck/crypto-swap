package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record RefundTransfer(
  String reference,
  int attempt,
  CryptoAmount amount,
  CryptoAmount withheld,
  String destinationAddress,
  TransferState state,
  @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee) {

  public RefundTransfer {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(withheld, "withheld");
    Objects.requireNonNull(destinationAddress, "destinationAddress");
    Objects.requireNonNull(state, "state");
    if (attempt < 1) {
      throw new IllegalArgumentException("A refund's attempt is 1 or more, got " + attempt);
    }
    if (amount.value().signum() <= 0) {
      throw new IllegalArgumentException("A refund has a positive amount, got " + amount);
    }
    if (withheld.value().signum() < 0 || withheld.asset() != amount.asset()) {
      throw new IllegalArgumentException("A refund withholds a non-negative amount in %s, got %s"
        .formatted(amount.asset(), withheld));
    }
    if (state == TransferState.COMPLETED && transactionHash == null) {
      throw new IllegalArgumentException("A completed refund has a transaction hash");
    }
  }

  public static RefundTransfer requested(String reference, CryptoAmount amount, CryptoAmount withheld,
    String destinationAddress) {
    return requested(reference, 1, amount, withheld, destinationAddress);
  }

  public static RefundTransfer requested(String reference, int attempt, CryptoAmount amount, CryptoAmount withheld,
    String destinationAddress) {
    return new RefundTransfer(reference, attempt, amount, withheld, destinationAddress, TransferState.REQUESTED, null,
      null);
  }

  public RefundTransfer settled(TransferResult result) {
    var settled = result.outcome() == TransferOutcome.COMPLETED ? TransferState.COMPLETED : TransferState.FAILED;
    return new RefundTransfer(reference, attempt, amount, withheld, destinationAddress, settled,
      result.transactionHash(),
      result.networkFee());
  }
}
