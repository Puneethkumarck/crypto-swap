package com.cryptoswap.exchange.client;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.time.Duration;

// A client for exchange-service at a base URL, with the client's own timeouts. A caller that
// learns the URL only at run time, such as exchange-service's business tests on a random port
// (ADR-0016), builds it here; every other caller takes the auto-configuration's bean.
@NoArgsConstructor(access = PRIVATE)
public final class ExchangeServiceClients {

  public static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
  // A guest query asks venue-service once, and venue-service-client reads for 13 s; reading for 15 s
  // lets the 503 or 500 that a slow venue-service causes reach the caller before its own timeout.
  public static final Duration READ_TIMEOUT = Duration.ofSeconds(15);

  public static ExchangeServiceClient create(String baseUrl) {
    return new DefaultExchangeServiceClient(
      DefaultExchangeServiceClient.feignClient(baseUrl, CONNECT_TIMEOUT, READ_TIMEOUT));
  }
}
