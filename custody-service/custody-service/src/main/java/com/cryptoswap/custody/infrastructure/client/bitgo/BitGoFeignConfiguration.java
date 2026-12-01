package com.cryptoswap.custody.infrastructure.client.bitgo;

import com.cryptoswap.custody.application.config.BitGoProperties;
import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;

// Applies to the BitGo client only: not a @Configuration, so no other client sends the token.
public class BitGoFeignConfiguration {

  @Bean
  RequestInterceptor bitGoAccessToken(BitGoProperties properties) {
    return template -> template.header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.accessToken());
  }
}
