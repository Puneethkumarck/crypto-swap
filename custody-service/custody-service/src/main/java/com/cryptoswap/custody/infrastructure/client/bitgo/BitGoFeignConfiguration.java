package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.cryptoswap.custody.application.config.BitGoProperties;
import feign.Client;
import feign.RequestInterceptor;
import feign.http2client.Http2Client;
import java.net.http.HttpClient;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;

public class BitGoFeignConfiguration {

  @Bean
  RequestInterceptor bitGoAccessToken(BitGoProperties properties) {
    return template -> template.header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.accessToken());
  }

  @Bean
  Client bitGoHttpClient() {
    return new DeadlineClient(new Http2Client(HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()));
  }
}
