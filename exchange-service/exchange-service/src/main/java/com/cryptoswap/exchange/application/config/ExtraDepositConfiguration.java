package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositMinimums;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ExtraDepositConfiguration {

  @Bean
  ExtraDepositMinimums extraDepositMinimums(ExtraDepositProperties properties) {
    return new ExtraDepositMinimums(properties.minimumReturn());
  }
}
