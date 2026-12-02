package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.exchange.model.core.DepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.LateDepositWindow;
import com.cryptoswap.exchange.domain.exchange.model.core.RequiredConfirmations;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// The clock domain code reads time from (ADR-0011), the deposit window an Exchange is created with, the late-deposit
// window after it, and the confirmations each Asset's deposit needs.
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

  // Refuses to start when the window is not positive.
  @Bean
  LateDepositWindow lateDepositWindow(ExchangeProperties properties) {
    return new LateDepositWindow(properties.lateDepositWindow());
  }

  // Refuses to start when an Asset has no count.
  @Bean
  RequiredConfirmations requiredConfirmations(DepositConfirmationsProperties properties) {
    return new RequiredConfirmations(properties.required());
  }
}
