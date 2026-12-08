package com.cryptoswap.exchange.domain.unassigneddeposit.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record UnassignedDepositReturnSettled(
  String reference,
  boolean completed,
  @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee,
  @Nullable String failureReason) {

  public UnassignedDepositReturnSettled {
    Objects.requireNonNull(reference, "reference");
    if (completed && (transactionHash == null || transactionHash.isBlank())) {
      throw new IllegalArgumentException("A completed return has a transaction hash");
    }
    if (!completed && (failureReason == null || failureReason.isBlank())) {
      throw new IllegalArgumentException("A failed return has a reason");
    }
  }
}
