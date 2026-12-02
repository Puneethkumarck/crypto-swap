package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.cryptoswap.custody.application.config.BitGoProperties;
import feign.Client;
import feign.RequestInterceptor;
import feign.http2client.Http2Client;
import java.net.http.HttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;

// Applies to the BitGo client only: not a @Configuration, so no other client sends the token.
public class BitGoFeignConfiguration {

  @Bean
  RequestInterceptor bitGoAccessToken(BitGoProperties properties) {
    return template -> template.header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.accessToken());
  }

  // The JDK HTTP client, which sends a POST once: Feign's default HttpURLConnection client sends a
  // request again by itself when the connection ends before an answer (sun.net.http.retryPost),
  // sparing only a body it streamed, and a send sent twice could move coins twice. The JDK client
  // retries only a connection it could not make. HTTP/1.1, since its cleartext HTTP/2 upgrade is
  // reset by some servers. Feign passes the configured connect and read timeouts with every
  // request; the JDK client's read timeout ends at the answer's headers, so DeadlineClient bounds
  // the whole call, body included, by the two (ADR-0022), and stops it following a redirect, which
  // would send a POST again.
  @Bean
  Client bitGoHttpClient() {
    return new DeadlineClient(new Http2Client(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()));
  }
}
