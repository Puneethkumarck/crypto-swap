package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public record VenueOrderResult(
  VenueOrderOutcome outcome,
  @Nullable String venueOrderReference,
  @Nullable CryptoAmount sold,
  @Nullable CryptoAmount unfilled,
  @Nullable CryptoAmount tradableRemainder,
  @Nullable CryptoAmount proceeds,
  @Nullable CryptoAmount venueFee,
  @Nullable String failureReason) {

  public VenueOrderResult {
    Objects.requireNonNull(outcome, "outcome");
    if (outcome == VenueOrderOutcome.COMPLETED) {
      Objects.requireNonNull(venueOrderReference, "venueOrderReference");
      var sent = requireNotNegative("sold", sold).asset();
      var left = requireIn("unfilled", requireNotNegative("unfilled", unfilled), sent);
      var tradable = requireIn("tradableRemainder", requireNotNegative("tradableRemainder", tradableRemainder), sent);
      var received = requireNotNegative("proceeds", proceeds).asset();
      requireIn("venueFee", requireNotNegative("venueFee", venueFee), received);
      if (tradable.isGreaterThan(left)) {
        throw new IllegalArgumentException("A Venue Order cannot have more tradable (%s) than unfilled (%s)"
          .formatted(tradableRemainder, unfilled));
      }
    }
  }

  public static VenueOrderResult completed(String venueOrderReference, CryptoAmount sold, CryptoAmount unfilled,
    CryptoAmount tradableRemainder, CryptoAmount proceeds, CryptoAmount venueFee) {
    return new VenueOrderResult(VenueOrderOutcome.COMPLETED, venueOrderReference, sold, unfilled, tradableRemainder,
      proceeds, venueFee, null);
  }

  public static VenueOrderResult failed(@Nullable String failureReason) {
    return new VenueOrderResult(VenueOrderOutcome.FAILED, null, null, null, null, null, null, failureReason);
  }

  private static CryptoAmount requireNotNegative(String name, @Nullable CryptoAmount amount) {
    Objects.requireNonNull(amount, name);
    if (amount.isNegative()) {
      throw new IllegalArgumentException("A Venue Order's %s is never negative, got %s".formatted(name, amount));
    }
    return amount;
  }

  private static CryptoAmount requireIn(String name, CryptoAmount amount, Asset asset) {
    if (amount.asset() != asset) {
      throw new IllegalArgumentException("A Venue Order's %s is in %s, got %s".formatted(name, asset, amount));
    }
    return amount;
  }
}
