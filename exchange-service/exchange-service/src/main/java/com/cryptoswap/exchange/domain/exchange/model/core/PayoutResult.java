package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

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

  public static PayoutResult completed(CryptoAmount amount, String venueWithdrawalReference, String transactionHash,
    CryptoAmount fee) {
    return new PayoutResult(PayoutOutcome.COMPLETED, amount, venueWithdrawalReference, transactionHash, fee, null);
  }

  public static PayoutResult failed(CryptoAmount amount, @Nullable String venueWithdrawalReference,
    @Nullable String failureReason) {
    return new PayoutResult(PayoutOutcome.FAILED, amount, venueWithdrawalReference, null, null, failureReason);
  }
}
