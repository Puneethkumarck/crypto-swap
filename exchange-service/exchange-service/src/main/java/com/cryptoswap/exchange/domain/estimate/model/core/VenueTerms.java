package com.cryptoswap.exchange.domain.estimate.model.core;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.common.model.CryptoAmount;
import java.math.BigDecimal;
import java.util.Objects;

public record VenueTerms(
  Pair pair,
  BigDecimal price,
  CryptoAmount venueMinimum,
  CryptoAmount venueMaximum,
  BigDecimal venueFeeRate,
  CryptoAmount networkFee) {

  public VenueTerms {
    Objects.requireNonNull(pair, "pair");
    Objects.requireNonNull(price, "price");
    Objects.requireNonNull(venueFeeRate, "venueFeeRate");
    requireAsset("venueMinimum", venueMinimum, pair.send());
    requireAsset("venueMaximum", venueMaximum, pair.send());
    requireAsset("networkFee", networkFee, pair.receive());
    if (price.signum() <= 0) {
      throw new IllegalArgumentException("The price must be positive, got " + price.toPlainString());
    }
    if (venueFeeRate.signum() < 0 || venueFeeRate.compareTo(BigDecimal.ONE) >= 0) {
      throw new IllegalArgumentException("A fee rate is at least 0 and below 1, got " + venueFeeRate.toPlainString());
    }
    if (networkFee.value().signum() < 0) {
      throw new IllegalArgumentException("The network fee cannot be negative, got " + networkFee);
    }
    if (!venueMinimum.isLessThan(venueMaximum)) {
      throw new IllegalArgumentException(
        "The Venue's minimum %s must be below its maximum %s".formatted(venueMinimum, venueMaximum));
    }
  }

  private static void requireAsset(String name, CryptoAmount amount, Asset asset) {
    Objects.requireNonNull(amount, name);
    if (amount.asset() != asset) {
      throw new IllegalArgumentException("%s must be in %s, got %s".formatted(name, asset, amount.asset()));
    }
  }
}
