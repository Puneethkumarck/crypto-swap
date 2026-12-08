package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// exchange-service's own copy of the transfer that moves an unclaimed deposit to the holding wallet (#34, ADR-0004):
// the request's reference, the amount moved, the amount withheld from the Guest for the move's network fee (zero for a
// token, whose fee is paid in ETH), where it stands, and once custody-service reports it, the transaction's hash and
// the network fee in the Asset it is paid in. Its state is not the Stage: a move whose result did not come in time is
// still REQUESTED.
public record HoldingMove(
  String reference,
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

  // A move just requested, with nothing reported yet.
  public static HoldingMove requested(String reference, CryptoAmount amount, CryptoAmount withheld) {
    return new HoldingMove(reference, amount, withheld, TransferState.REQUESTED, null, null);
  }

  // The move as custody-service reported it: completed or failed, with the hash and fee it gave.
  public HoldingMove settled(TransferResult result) {
    var settled = result.outcome() == TransferOutcome.COMPLETED ? TransferState.COMPLETED : TransferState.FAILED;
    return new HoldingMove(reference, amount, withheld, settled, result.transactionHash(), result.networkFee());
  }
}
