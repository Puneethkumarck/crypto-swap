package com.cryptoswap.exchange.api.model;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;

@NoArgsConstructor(access = PRIVATE)
public final class GuestRoutes {

  public static final String ASSETS = "/v1/guest/assets";
  public static final String PAIRS = "/v1/guest/pairs";
  public static final String LIMITS = "/v1/guest/limits";
  public static final String ESTIMATES = "/v1/guest/estimates";
  public static final String EXCHANGES = "/v1/guest/exchanges";
  public static final String EXCHANGE = "/v1/guest/exchanges/{exchangeId}";
  public static final String REFUND_ADDRESS = "/v1/guest/exchanges/{exchangeId}/refund-address";
  public static final String APPROVAL = "/v1/guest/exchanges/{exchangeId}/approval";

  public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

  public static final String CLIENT_IP_HEADER = "X-Client-IP";
}
