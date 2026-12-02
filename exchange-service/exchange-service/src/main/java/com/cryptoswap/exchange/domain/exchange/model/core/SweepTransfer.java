package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// exchange-service's own copy of the transfer that sweeps an Exchange's deposit to the Venue (ADR-0002): the
// request's reference, the amount and the Venue's funding address it was sent to, where it stands, and once
// custody-service reports it, the transaction's hash and the network fee in the Asset it is paid in. Its state is
// not the Stage: a sweep whose result did not come in time is still REQUESTED.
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

  // A sweep just requested, with nothing reported yet.
  public static SweepTransfer requested(String reference, CryptoAmount amount, String destinationAddress) {
    return new SweepTransfer(reference, amount, destinationAddress, TransferState.REQUESTED, null, null);
  }

  // The sweep as custody-service reported it: completed or failed, with the hash and fee it gave.
  public SweepTransfer settled(TransferResult result) {
    var settled = result.outcome() == TransferOutcome.COMPLETED ? TransferState.COMPLETED : TransferState.FAILED;
    return new SweepTransfer(reference, amount, destinationAddress, settled, result.transactionHash(),
      result.networkFee());
  }
}
