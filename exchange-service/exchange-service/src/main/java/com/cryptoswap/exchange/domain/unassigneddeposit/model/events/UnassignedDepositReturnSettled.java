package com.cryptoswap.exchange.domain.unassigneddeposit.model.events;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// custody-service settled the return of an unassigned deposit, named by its reference: completed with the send's
// hash and, when the vendor reported it, the network fee in the Asset it was paid in; or failed with the reason, and
// with the hash and fee when an accepted send failed on chain.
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
