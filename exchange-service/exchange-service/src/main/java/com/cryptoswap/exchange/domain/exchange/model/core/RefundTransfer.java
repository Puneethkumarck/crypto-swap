package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// exchange-service's own copy of the transfer that refunds an Exchange's deposit to its Refund Address (#30): the
// request's reference, the amount sent, the amount withheld for the network fee (zero for a token, whose fee is paid
// in ETH), the Refund Address, where it stands, and once custody-service reports it, the transaction's hash and the
// network fee in the Asset it is paid in. Its state is not the Stage: a refund whose result did not come in time is
// still REQUESTED.
public record RefundTransfer(
  String reference,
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

  // A refund just requested, with nothing reported yet.
  public static RefundTransfer requested(String reference, CryptoAmount amount, CryptoAmount withheld,
    String destinationAddress) {
    return new RefundTransfer(reference, amount, withheld, destinationAddress, TransferState.REQUESTED, null, null);
  }

  // The refund as custody-service reported it: completed or failed, with the hash and fee it gave.
  public RefundTransfer settled(TransferResult result) {
    var settled = result.outcome() == TransferOutcome.COMPLETED ? TransferState.COMPLETED : TransferState.FAILED;
    return new RefundTransfer(reference, amount, withheld, destinationAddress, settled, result.transactionHash(),
      result.networkFee());
  }
}
