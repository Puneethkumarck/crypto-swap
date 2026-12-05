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
  public static final String EXCHANGES = "/v1/guest/exchanges";
  public static final String EXCHANGE = "/v1/guest/exchanges/{exchangeId}";
  // Where a Guest gives the Refund Address an Exchange in Refund Pending waits for (#31).
  public static final String REFUND_ADDRESS = "/v1/guest/exchanges/{exchangeId}/refund-address";
  // Where a Guest answers the new Estimate an Exchange in Awaiting Approval waits on (#32).
  public static final String APPROVAL = "/v1/guest/exchanges/{exchangeId}/approval";

  // The header that makes a creation, a Refund Address given (#31), or an answer to a new Estimate (#32), safe to retry: a random (version 4) UUID the
  // browser makes.
  public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

  // The Guest's address, which the ingress strips from the client's request and sets (ADR-0027). The browser never
  // sends it; a caller behind the ingress, such as exchange-service-client's, sends its client's.
  public static final String CLIENT_IP_HEADER = "X-Client-IP";
}
