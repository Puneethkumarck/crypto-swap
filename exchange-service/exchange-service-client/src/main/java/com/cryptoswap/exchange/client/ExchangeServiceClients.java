package com.cryptoswap.exchange.client;

import static lombok.AccessLevel.PRIVATE;

import lombok.NoArgsConstructor;
import java.time.Duration;

@NoArgsConstructor(access = PRIVATE)
public final class ExchangeServiceClients {

  public static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
  public static final Duration READ_TIMEOUT = Duration.ofSeconds(17);

  public static ExchangeServiceClient create(String baseUrl) {
    return new DefaultExchangeServiceClient(
      DefaultExchangeServiceClient.feignClient(baseUrl, CONNECT_TIMEOUT, READ_TIMEOUT));
  }
}
