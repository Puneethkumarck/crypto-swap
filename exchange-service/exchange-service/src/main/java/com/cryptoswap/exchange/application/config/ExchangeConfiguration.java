package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.estimate.model.core.Margin;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

@Configuration(proxyBeanMethods = false)
@EnableResilientMethods
public class ExchangeConfiguration {

  @Bean
  Margin margin(EstimateProperties properties) {
    return new Margin(properties.margin());
  }
}
