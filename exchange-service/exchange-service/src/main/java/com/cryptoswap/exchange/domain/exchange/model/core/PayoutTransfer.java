package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// exchange-service's own copy of the withdrawal that pays an Exchange out from the Venue to the Recipient Address
// (#28): the request's reference, the amount withdrawn and the address, where it stands, and once venue-service
// reports it, the Venue's withdrawal reference, and the transaction's hash, the network fee and the amount the Guest
// received, or the reason it failed. The Venue takes its fee out of the amount, so the amount paid out is the amount
// less the fee; this is unverified against Binance until the vendor sandbox checks (#47). Its state is not the
// Stage: a payout whose result did not come in time is still REQUESTED.
public record PayoutTransfer(
  String reference,
  CryptoAmount amount,
  String recipientAddress,
  TransferState state,
  @Nullable String venueWithdrawalReference,
  @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee,
  @Nullable CryptoAmount paidOut,
  @Nullable String failureReason) {

  public PayoutTransfer {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(recipientAddress, "recipientAddress");
    Objects.requireNonNull(state, "state");
    if (!amount.isPositive()) {
      throw new IllegalArgumentException("A payout has a positive amount, got " + amount);
    }
    if (state == TransferState.COMPLETED && (transactionHash == null || networkFee == null || paidOut == null)) {
      throw new IllegalArgumentException("A completed payout has its hash, network fee and amount paid out");
    }
    if (paidOut != null && (paidOut.asset() != amount.asset() || !paidOut.isPositive())) {
      throw new IllegalArgumentException("A payout pays out a positive amount of %s, got %s".formatted(
        amount.asset(), paidOut));
    }
  }

  // A payout just requested, with nothing reported yet.
  public static PayoutTransfer requested(String reference, CryptoAmount amount, String recipientAddress) {
    return new PayoutTransfer(reference, amount, recipientAddress, TransferState.REQUESTED, null, null, null, null,
      null);
  }

  // The payout as venue-service reported it: completed, with its hash, fee and the amount paid out, the amount less
  // the fee; or failed, with the reason.
  public PayoutTransfer settled(PayoutResult result) {
    if (result.outcome() == PayoutOutcome.COMPLETED) {
      var fee = Objects.requireNonNull(result.fee(), "fee");
      return new PayoutTransfer(reference, amount, recipientAddress, TransferState.COMPLETED,
        result.venueWithdrawalReference(), result.transactionHash(), fee, CryptoAmount.difference(amount, fee), null);
    }
    return new PayoutTransfer(reference, amount, recipientAddress, TransferState.FAILED,
      result.venueWithdrawalReference(), null, null, null, result.failureReason());
  }
}
