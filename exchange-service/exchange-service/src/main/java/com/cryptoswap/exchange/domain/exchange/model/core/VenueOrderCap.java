package com.cryptoswap.exchange.domain.exchange.model.core;

public record VenueOrderCap(int max) {

  public static final int HIGHEST = 99;

  public VenueOrderCap {
    if (max < 1 || max > HIGHEST) {
      throw new IllegalArgumentException("A Venue Order cap is between 1 and %d, got %d".formatted(HIGHEST, max));
    }
  }

  public boolean allows(int number) {
    return number <= max;
  }
}
