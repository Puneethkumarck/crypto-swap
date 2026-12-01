package com.cryptoswap.venue.api.model;

// venue-service's internal routes (ADR-0017), shared by its controller and its client.
public final class VenueRoutes {

  public static final String QUOTES = "/internal/v1/quotes";
  public static final String FUNDING_ADDRESSES = "/internal/v1/funding-addresses";

  private VenueRoutes() {
  }
}
