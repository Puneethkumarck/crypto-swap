package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record ExchangeTransfer(
  TransferKind kind,
  String reference,
  CryptoAmount amount,
  @Nullable CryptoAmount withheld,
  @Nullable String destinationAddress,
  TransferState state,
  @Nullable String transactionHash,
  @Nullable CryptoAmount networkFee,
  @Nullable String venueWithdrawalReference,
  @Nullable CryptoAmount amountReceived,
  @Nullable String failureReason) {

  public ExchangeTransfer {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(state, "state");
    if (!amount.isPositive()) {
      throw new IllegalArgumentException("A transfer has a positive amount, got " + amount);
    }
    if (withheld != null && withheld.asset() != amount.asset()) {
      throw new IllegalArgumentException("A transfer withholds in %s, got %s".formatted(amount.asset(), withheld));
    }
  }

  public static ExchangeTransfer of(SweepTransfer sweep) {
    return new ExchangeTransfer(TransferKind.SWEEP, sweep.reference(), sweep.amount(), null,
      sweep.destinationAddress(), sweep.state(), sweep.transactionHash(), sweep.networkFee(), null, null, null);
  }

  public static ExchangeTransfer of(PayoutTransfer payout) {
    return new ExchangeTransfer(TransferKind.PAYOUT, payout.reference(), payout.amount(), null,
      payout.recipientAddress(), payout.state(), payout.transactionHash(), payout.networkFee(),
      payout.venueWithdrawalReference(), payout.paidOut(), payout.failureReason());
  }

  public static ExchangeTransfer of(VenueReturnTransfer venueReturn) {
    return new ExchangeTransfer(TransferKind.VENUE_RETURN, venueReturn.reference(), venueReturn.amount(), null,
      venueReturn.refundAddress(), venueReturn.state(), venueReturn.transactionHash(), venueReturn.networkFee(),
      venueReturn.venueWithdrawalReference(), venueReturn.amountReceived(), venueReturn.failureReason());
  }

  public static ExchangeTransfer of(HoldingMove move) {
    return new ExchangeTransfer(TransferKind.HOLDING_MOVE, move.reference(), move.amount(), move.withheld(), null,
      move.state(), move.transactionHash(), move.networkFee(), null, null, null);
  }

  public static ExchangeTransfer of(RefundTransfer refund, boolean fromHoldingWallet) {
    var kind = fromHoldingWallet ? TransferKind.REFUND_FROM_HOLDING : TransferKind.REFUND;
    return new ExchangeTransfer(kind, refund.reference(), refund.amount(), refund.withheld(),
      refund.destinationAddress(), refund.state(), refund.transactionHash(), refund.networkFee(), null, null, null);
  }
}
