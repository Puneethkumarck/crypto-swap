package com.cryptoswap.ledger.application.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class LedgerConfiguration {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }
}
