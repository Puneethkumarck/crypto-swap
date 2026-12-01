package com.cryptoswap.venue.infrastructure.client.binance;

import com.cryptoswap.venue.application.config.BinanceProperties;
import java.time.Clock;
import org.springframework.context.annotation.Bean;

// The Binance client's own configuration, applied to it alone; not a @Configuration, so it is not
// picked up for any other client.
class BinanceFeignConfiguration {

  @Bean
  BinanceSigningInterceptor binanceSigningInterceptor(BinanceProperties properties, Clock clock) {
    return new BinanceSigningInterceptor(properties.apiKey(), new BinanceRequestSigner(properties.secretKey(), clock));
  }
}
