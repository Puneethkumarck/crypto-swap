package com.cryptoswap.exchange.client;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnProperty("application.clients.exchange-service.url")
@EnableConfigurationProperties(ExchangeServiceClientAutoConfiguration.ClientProperties.class)
public class ExchangeServiceClientAutoConfiguration {

  @ConfigurationProperties("application.clients.exchange-service")
  public record ClientProperties(String url) {
  }

  @Bean
  @ConditionalOnMissingBean
  ExchangeServiceClient exchangeServiceClient(ClientProperties properties) {
    return ExchangeServiceClients.create(properties.url());
  }
}
