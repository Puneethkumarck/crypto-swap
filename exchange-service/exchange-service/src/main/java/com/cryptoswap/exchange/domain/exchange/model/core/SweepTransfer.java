package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record SweepTransfer(
  String reference,
  CryptoAmount amount,
  String destinationAddress,
  TransferState state,
  @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee) {

  public SweepTransfer {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(destinationAddress, "destinationAddress");
    Objects.requireNonNull(state, "state");
    if (amount.value().signum() <= 0) {
      throw new IllegalArgumentException("A sweep has a positive amount, got " + amount);
    }
    if (state == TransferState.COMPLETED && transactionHash == null) {
      throw new IllegalArgumentException("A completed sweep has a transaction hash");
    }
  }

  public static SweepTransfer requested(String reference, CryptoAmount amount, String destinationAddress) {
    return new SweepTransfer(reference, amount, destinationAddress, TransferState.REQUESTED, null, null);
  }

  public SweepTransfer settled(TransferResult result) {
    var settled = result.outcome() == TransferOutcome.COMPLETED ? TransferState.COMPLETED : TransferState.FAILED;
    return new SweepTransfer(reference, amount, destinationAddress, settled, result.transactionHash(),
      result.networkFee());
  }
}
