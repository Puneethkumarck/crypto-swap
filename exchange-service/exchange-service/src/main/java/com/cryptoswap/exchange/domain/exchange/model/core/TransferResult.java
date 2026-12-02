package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// custody-service's one result for a transfer request: how it ended, the transaction's hash and the network fee
// paid, in the Asset it is paid in (ETH for an ERC-20 transfer). A completed transfer always has its hash; a failed
// one has it only when a send the vendor accepted failed on chain. The fee is there when the vendor reported it.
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
