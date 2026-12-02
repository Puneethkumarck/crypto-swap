package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.exchange.model.core.DepositWindow;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// The clock domain code reads time from (ADR-0011) and the deposit window an Exchange is created with.
@Configuration(proxyBeanMethods = false)
public class ExchangeCreationConfiguration {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  DepositWindow depositWindow(ExchangeProperties properties) {
    return new DepositWindow(properties.depositWindow());
  }
}
