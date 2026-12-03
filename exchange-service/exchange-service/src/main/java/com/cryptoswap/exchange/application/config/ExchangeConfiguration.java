package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.estimate.model.core.Margin;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

// @EnableResilientMethods turns on @Retryable on the reads of ledger-service and compliance-service for the Ops
// Console (#36), and on creation's Recipient Address screening, which compliance-service answers idempotently (#115).
@Configuration(proxyBeanMethods = false)
@EnableResilientMethods
public class ExchangeConfiguration {

  @Bean
  Margin margin(EstimateProperties properties) {
    return new Margin(properties.margin());
  }
}
