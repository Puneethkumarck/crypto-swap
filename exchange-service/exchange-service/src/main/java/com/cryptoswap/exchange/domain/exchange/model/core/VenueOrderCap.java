package com.cryptoswap.exchange.domain.exchange.model.core;

// The most Venue Orders one Exchange places; past it the Exchange stops for an operator (#26). It is configuration.
// At most 99, so an order's reference, which ends in its number, fits the 64 characters venue-service takes.
public record VenueOrderCap(int max) {

  public static final int HIGHEST = 99;

  public VenueOrderCap {
    if (max < 1 || max > HIGHEST) {
      throw new IllegalArgumentException("A Venue Order cap is between 1 and %d, got %d".formatted(HIGHEST, max));
    }
  }

  // Whether an Exchange may place order number n.
  public boolean allows(int number) {
    return number <= max;
  }
}
