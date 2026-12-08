package com.cryptoswap.exchange.infrastructure.client.postmark;

import com.cryptoswap.exchange.application.config.PostmarkProperties;
import feign.Client;
import feign.RequestInterceptor;
import feign.http2client.Http2Client;
import java.net.http.HttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class PostmarkFeignConfiguration {

  static final String SERVER_TOKEN_HEADER = "X-Postmark-Server-Token";

  @Bean
  RequestInterceptor postmarkServerToken(PostmarkProperties properties) {
    return template -> template.header(SERVER_TOKEN_HEADER, properties.serverToken())
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE);
  }

  @Bean
  Client postmarkHttpClient() {
    return new Http2Client(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build());
  }
}
