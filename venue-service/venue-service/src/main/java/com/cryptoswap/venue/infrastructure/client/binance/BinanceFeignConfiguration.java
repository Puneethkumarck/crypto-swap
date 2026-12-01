package com.cryptoswap.venue.infrastructure.client.binance;

import com.cryptoswap.venue.application.config.BinanceProperties;
import feign.Client;
import feign.http2client.Http2Client;
import java.net.http.HttpClient;
import java.time.Clock;
import org.springframework.context.annotation.Bean;

// The Binance client's own configuration, applied to it alone; not a @Configuration, so it is not
// picked up for any other client.
class BinanceFeignConfiguration {

  @Bean
  BinanceSigningInterceptor binanceSigningInterceptor(BinanceProperties properties, Clock clock) {
    return new BinanceSigningInterceptor(properties.apiKey(), new BinanceRequestSigner(properties.secretKey(), clock));
  }

  // The JDK HTTP client, which sends a POST once: Feign's default HttpURLConnection client sends it
  // again by itself when the connection ends before an answer (sun.net.http.retryPost), and a
  // placement sent twice could trade twice. The JDK client retries only a connection it could not
  // make. HTTP/1.1, since its cleartext HTTP/2 upgrade is reset by some servers. The connect and
  // read timeouts are the client's configured ones, which Feign passes with every request.
  @Bean
  Client binanceHttpClient() {
    return new Http2Client(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build());
  }
}
