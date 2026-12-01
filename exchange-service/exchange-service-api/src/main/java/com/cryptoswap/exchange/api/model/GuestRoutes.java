package com.cryptoswap.exchange.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

// exchange-service's public routes for Guests (ADR-0012), shared by its controller and its client.
@NoArgsConstructor(access = PRIVATE)
public final class GuestRoutes {

  public static final String ASSETS = "/v1/guest/assets";
  public static final String PAIRS = "/v1/guest/pairs";
  public static final String LIMITS = "/v1/guest/limits";
  public static final String ESTIMATES = "/v1/guest/estimates";
}
