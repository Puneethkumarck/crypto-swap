package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.creationlimit.model.core.CreationLimits;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKeyHasher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class CreationLimitsConfiguration {

  @Bean
  IpKeyHasher ipKeyHasher(CreationLimitsProperties properties) {
    return new IpKeyHasher(properties.ipKeySecret());
  }

  @Bean
  CreationLimits creationLimits(CreationLimitsProperties properties) {
    return new CreationLimits(properties.rate().maxAttempts(), properties.rate().window(),
      properties.maxOpenUnfunded());
  }
}
