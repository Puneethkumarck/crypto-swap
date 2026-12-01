package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.estimate.model.core.Margin;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ExchangeConfiguration {

  @Bean
  Margin margin(EstimateProperties properties) {
    return new Margin(properties.margin());
  }
}
