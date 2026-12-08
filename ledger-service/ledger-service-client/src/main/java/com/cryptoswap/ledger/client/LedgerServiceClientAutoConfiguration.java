package com.cryptoswap.ledger.client;

import java.time.Duration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
@ConditionalOnProperty("application.clients.ledger.url")
@EnableConfigurationProperties(LedgerServiceClientAutoConfiguration.ClientProperties.class)
public class LedgerServiceClientAutoConfiguration {

  public static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
  public static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

  @ConfigurationProperties("application.clients.ledger")
  public record ClientProperties(String url) {
  }

  @Bean
  @ConditionalOnMissingBean
  LedgerServiceClient ledgerServiceClient(ClientProperties properties) {
    return new DefaultLedgerServiceClient(DefaultLedgerServiceClient.feignClient(properties.url(),
      CONNECT_TIMEOUT, READ_TIMEOUT));
  }
}
