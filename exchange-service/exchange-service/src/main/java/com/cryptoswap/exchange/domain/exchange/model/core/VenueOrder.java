package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record VenueOrder(
  int number,
  String reference,
  CryptoAmount amount,
  Asset receiveAsset,
  VenueOrderState state,
  @Nullable String venueOrderReference,
  @Nullable CryptoAmount sold,
  @Nullable CryptoAmount unfilled,
  @Nullable CryptoAmount tradableRemainder,
  @Nullable CryptoAmount proceeds,
  @Nullable CryptoAmount venueFee,
  @Nullable String failureReason) {

  public VenueOrder {
    Objects.requireNonNull(reference, "reference");
    Objects.requireNonNull(amount, "amount");
    Objects.requireNonNull(receiveAsset, "receiveAsset");
    Objects.requireNonNull(state, "state");
    if (number < 1) {
      throw new IllegalArgumentException("A Venue Order's number is counted from 1, got " + number);
    }
    if (!amount.isPositive()) {
      throw new IllegalArgumentException("A Venue Order has a positive amount, got " + amount);
    }
    if (state == VenueOrderState.COMPLETED && (sold == null || unfilled == null || tradableRemainder == null
      || proceeds == null || venueFee == null)) {
      throw new IllegalArgumentException("A completed Venue Order has all its figures");
    }
  }

  public static VenueOrder requested(int number, String reference, CryptoAmount amount, Asset receiveAsset) {
    return new VenueOrder(number, reference, amount, receiveAsset, VenueOrderState.REQUESTED, null, null, null, null,
      null, null, null);
  }

  public VenueOrder settled(VenueOrderResult result) {
    if (result.outcome() == VenueOrderOutcome.FAILED) {
      return new VenueOrder(number, reference, amount, receiveAsset, VenueOrderState.FAILED, null, null, null, null,
        null, null, result.failureReason());
    }
    var sold = Objects.requireNonNull(result.sold());
    var proceeds = Objects.requireNonNull(result.proceeds());
    if (sold.asset() != amount.asset() || proceeds.asset() != receiveAsset) {
      throw new IllegalArgumentException("Venue Order %s reports %s for %s, not %s for %s".formatted(reference,
        sold.asset(), proceeds.asset(), amount.asset(), receiveAsset));
    }
    return new VenueOrder(number, reference, amount, receiveAsset, VenueOrderState.COMPLETED,
      result.venueOrderReference(), sold, result.unfilled(), result.tradableRemainder(), proceeds, result.venueFee(),
      null);
  }

  public CryptoAmount leftover() {
    return CryptoAmount.difference(completedFigure(unfilled), completedFigure(tradableRemainder));
  }

  public boolean posts() {
    return completedFigure(sold).isPositive() || leftover().isPositive();
  }

  public boolean reprices() {
    return completedFigure(tradableRemainder).isPositive();
  }

  public ConversionStep step() {
    return switch (state) {
      case REQUESTED -> throw new IllegalStateException("Venue Order %s has not settled".formatted(reference));
      case FAILED -> ConversionStep.STOP;
      case COMPLETED -> ConversionStep.afterCompleted(posts(), reprices());
    };
  }

  private CryptoAmount completedFigure(@Nullable CryptoAmount figure) {
    if (state != VenueOrderState.COMPLETED || figure == null) {
      throw new IllegalStateException("Venue Order %s has not completed".formatted(reference));
    }
    return figure;
  }
}
