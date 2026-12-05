package com.cryptoswap.exchange.infrastructure.client.postmark;

import com.cryptoswap.exchange.application.config.PostmarkProperties;
import feign.Client;
import feign.RequestInterceptor;
import feign.http2client.Http2Client;
import java.net.http.HttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

// Applies to the Postmark client only: not a @Configuration, so no other client sends the token.
class PostmarkFeignConfiguration {

  static final String SERVER_TOKEN_HEADER = "X-Postmark-Server-Token";

  @Bean
  RequestInterceptor postmarkServerToken(PostmarkProperties properties) {
    return template -> template.header(SERVER_TOKEN_HEADER, properties.serverToken())
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
  }

  // The JDK HTTP client, which sends a POST once: Feign's default HttpURLConnection client sends a request again by
  // itself when the connection ends before an answer (sun.net.http.retryPost), and a notice sent twice reaches the
  // Guest twice. The JDK client retries only a connection it could not make. HTTP/1.1, since its cleartext HTTP/2
  // upgrade is reset by some servers. The client's configuration in application.yml follows no redirect, which would
  // send the POST again.
  @Bean
  Client postmarkHttpClient() {
    return new Http2Client(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build());
  }
}
