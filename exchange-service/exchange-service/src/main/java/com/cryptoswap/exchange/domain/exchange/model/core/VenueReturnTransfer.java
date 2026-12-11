package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record VenueReturnTransfer(
  String reference,
  int attempt,
  CryptoAmount amount,
  String refundAddress,
  TransferState state,
  @Nullable String venueWithdrawalReference,
  @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee,
  @Nullable CryptoAmount amountReceived,
  @Nullable String failureReason) {

  public VenueReturnTransfer {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(refundAddress, "refundAddress");
    Objects.requireNonNull(state, "state");
    if (attempt < 1) {
      throw new IllegalArgumentException("A return's attempt is 1 or more, got " + attempt);
    }
    if (!amount.isPositive()) {
      throw new IllegalArgumentException("A return has a positive amount, got " + amount);
    }
    if (state == TransferState.COMPLETED && (transactionHash == null || networkFee == null || amountReceived == null)) {
      throw new IllegalArgumentException("A completed return has its hash, network fee and amount received");
    }
    if (amountReceived != null && (amountReceived.asset() != amount.asset() || !amountReceived.isPositive())) {
      throw new IllegalArgumentException("A return pays a positive amount of %s, got %s".formatted(amount.asset(),
        amountReceived));
    }
  }

  public static VenueReturnTransfer requested(String reference, int attempt, CryptoAmount amount,
    String refundAddress) {
    return new VenueReturnTransfer(reference, attempt, amount, refundAddress, TransferState.REQUESTED, null, null,
      null, null, null);
  }

  public VenueReturnTransfer settled(PayoutResult result) {
    if (result.outcome() == PayoutOutcome.COMPLETED) {
      var fee = Objects.requireNonNull(result.fee(), "fee");
      return new VenueReturnTransfer(reference, attempt, amount, refundAddress, TransferState.COMPLETED,
        result.venueWithdrawalReference(), result.transactionHash(), fee, CryptoAmount.difference(amount, fee), null);
    }
    return new VenueReturnTransfer(reference, attempt, amount, refundAddress, TransferState.FAILED,
      result.venueWithdrawalReference(), null, null, null, result.failureReason());
  }
}
