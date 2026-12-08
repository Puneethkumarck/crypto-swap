package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record TransferResult(TransferOutcome outcome, @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee) {

  public TransferResult {
    Objects.requireNonNull(outcome, "outcome");
    if (outcome == TransferOutcome.COMPLETED && transactionHash == null) {
      throw new IllegalArgumentException("A completed transfer has a transaction hash");
    }
    if (networkFee != null && networkFee.value().signum() < 0) {
      throw new IllegalArgumentException("A network fee is never negative, got " + networkFee);
    }
  }
}
