package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.creationlimit.model.core.CreationLimits;
import com.cryptoswap.exchange.domain.creationlimit.model.core.IpKeyHasher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// The limits on creating Exchanges per IP key and the hasher that makes the key (#46, ADR-0027). Each refuses to start
// on a value out of range: a secret under 32 characters, a limit below 1, a window that is not positive.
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
