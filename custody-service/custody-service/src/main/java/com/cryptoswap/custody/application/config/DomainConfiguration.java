package com.cryptoswap.custody.application.config;

import com.cryptoswap.custody.domain.depositaddress.model.core.PoolCapacities;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class DomainConfiguration {

  // The one place the system clock is read; domain code takes this bean (ADR-0011).
  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  PoolCapacities poolCapacities(DepositAddressPoolProperties properties) {
    return new PoolCapacities(properties.capacity());
  }
}
