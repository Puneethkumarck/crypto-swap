package com.cryptoswap.exchange.domain.exchange.model.core;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

// venue-service's one result for a Venue Order request. A completed order has the Venue's order reference and every
// figure: what it sold, left unfilled and could still sell (the tradable remainder), all in the Asset sent, and its
// gross proceeds and the Venue's fee, in the Asset received. None is negative, and the tradable remainder is never
// more than what was left unfilled. A failed order placed nothing, and has the reason.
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

  // A completed order's result.
  public static VenueOrderResult completed(String venueOrderReference, CryptoAmount sold, CryptoAmount unfilled,
    CryptoAmount tradableRemainder, CryptoAmount proceeds, CryptoAmount venueFee) {
    return new VenueOrderResult(VenueOrderOutcome.COMPLETED, venueOrderReference, sold, unfilled, tradableRemainder,
      proceeds, venueFee, null);
  }

  // A failed order's result.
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
