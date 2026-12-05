package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// venue-service's one result for the payout's withdrawal: how it ended and the amount it was asked to withdraw. A
// completed withdrawal has the transaction's hash and the Venue's fee, in the amount's Asset and below it: the Venue
// takes the fee out of the amount, so the Guest receives the rest. The Venue's withdrawal reference is there once the
// Venue accepted the withdrawal; a failed one has the reason.
public record PayoutResult(
  PayoutOutcome outcome,
  CryptoAmount amount,
  @Nullable String venueWithdrawalReference,
  @Nullable String transactionHash,
  @Nullable CryptoAmount fee,
  @Nullable String failureReason) {

  public PayoutResult {
    Objects.requireNonNull(outcome, "outcome");
    Objects.requireNonNull(amount, "amount");
    if (!amount.isPositive()) {
      throw new IllegalArgumentException("A payout has a positive amount, got " + amount);
    }
    if (outcome == PayoutOutcome.COMPLETED) {
      if (transactionHash == null || transactionHash.isBlank()) {
        throw new IllegalArgumentException("A completed payout has a transaction hash");
      }
      Objects.requireNonNull(fee, "fee");
    }
    if (fee != null) {
      if (fee.asset() != amount.asset()) {
        throw new IllegalArgumentException("A payout's fee is in its Asset %s, got %s".formatted(amount.asset(), fee));
      }
      if (fee.isNegative() || !fee.isLessThan(amount)) {
        throw new IllegalArgumentException("A payout's fee is at least 0 and below %s, got %s".formatted(amount, fee));
      }
    }
  }

  // A completed withdrawal's result.
  public static PayoutResult completed(CryptoAmount amount, String venueWithdrawalReference, String transactionHash,
    CryptoAmount fee) {
    return new PayoutResult(PayoutOutcome.COMPLETED, amount, venueWithdrawalReference, transactionHash, fee, null);
  }

  // A failed withdrawal's result.
  public static PayoutResult failed(CryptoAmount amount, @Nullable String venueWithdrawalReference,
    @Nullable String failureReason) {
    return new PayoutResult(PayoutOutcome.FAILED, amount, venueWithdrawalReference, null, null, failureReason);
  }
}
