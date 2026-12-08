package com.cryptoswap.venue.infrastructure.client.binance;

import com.cryptoswap.venue.application.config.BinanceProperties;
import feign.Client;
import feign.http2client.Http2Client;
import java.net.http.HttpClient;
import java.time.Clock;
import org.springframework.context.annotation.Bean;

class BinanceFeignConfiguration {

  @Bean
  BinanceSigningInterceptor binanceSigningInterceptor(BinanceProperties properties, Clock clock) {
    return new BinanceSigningInterceptor(properties.apiKey(), new BinanceRequestSigner(properties.secretKey(), clock));
  }

  @Bean
  Client binanceHttpClient() {
    return new Http2Client(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build());
  }
}
