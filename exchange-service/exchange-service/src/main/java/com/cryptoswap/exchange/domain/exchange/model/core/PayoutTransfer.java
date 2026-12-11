package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record PayoutTransfer(
  String reference,
  int attempt,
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
    if (attempt < 1) {
      throw new IllegalArgumentException("A payout's attempt is 1 or more, got " + attempt);
    }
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

  public static PayoutTransfer requested(String reference, CryptoAmount amount, String recipientAddress) {
    return requested(reference, 1, amount, recipientAddress);
  }

  public static PayoutTransfer requested(String reference, int attempt, CryptoAmount amount,
    String recipientAddress) {
    return new PayoutTransfer(reference, attempt, amount, recipientAddress, TransferState.REQUESTED, null, null, null,
      null,
      null);
  }

  public PayoutTransfer settled(PayoutResult result) {
    if (result.outcome() == PayoutOutcome.COMPLETED) {
      var fee = Objects.requireNonNull(result.fee(), "fee");
      return new PayoutTransfer(reference, attempt, amount, recipientAddress, TransferState.COMPLETED,
        result.venueWithdrawalReference(), result.transactionHash(), fee, CryptoAmount.difference(amount, fee), null);
    }
    return new PayoutTransfer(reference, attempt, amount, recipientAddress, TransferState.FAILED,
      result.venueWithdrawalReference(), null, null, null, result.failureReason());
  }
}
