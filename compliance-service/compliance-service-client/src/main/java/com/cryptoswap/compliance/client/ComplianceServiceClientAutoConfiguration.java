package com.cryptoswap.compliance.client;

import java.time.Duration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.context.annotation.Bean;

// Gives a service that depends on compliance-service-client a ComplianceServiceClient, from
// application.clients.compliance.url alone (ADR-0017: no credential).
@AutoConfiguration
@ConditionalOnProperty("application.clients.compliance.url")
@EnableConfigurationProperties(ComplianceServiceClientAutoConfiguration.ClientProperties.class)
public class ComplianceServiceClientAutoConfiguration {

  @ConfigurationProperties("application.clients.compliance")
  public record ClientProperties(
    String url,
    @DefaultValue("2s") Duration connectTimeout,
    @DefaultValue("5s") Duration readTimeout) {
  }

  @Bean
  @ConditionalOnMissingBean
  ComplianceServiceClient complianceServiceClient(ClientProperties properties) {
    return new DefaultComplianceServiceClient(DefaultComplianceServiceClient.feignClient(properties.url(),
      properties.connectTimeout(), properties.readTimeout()));
  }
}
