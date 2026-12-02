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
  // A guest query asks venue-service once. venue-service-client connects within 2 s and reads within
  // 13 s, so exchange-service has its answer, or its 503 or 500, by 15 s; reading for 17 s leaves the
  // caller 2 s to receive it before its own timeout. A creation answers within exchange-service's 15 s
  // creation budget (application.exchange.creation-timeout), so change both together.
  public static final Duration READ_TIMEOUT = Duration.ofSeconds(17);

  public static ExchangeServiceClient create(String baseUrl) {
    return new DefaultExchangeServiceClient(
      DefaultExchangeServiceClient.feignClient(baseUrl, CONNECT_TIMEOUT, READ_TIMEOUT));
  }
}
