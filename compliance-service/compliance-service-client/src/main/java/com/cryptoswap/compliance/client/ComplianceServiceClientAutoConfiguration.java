package com.cryptoswap.compliance.client;

import java.time.Duration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

// Gives a service that depends on compliance-service-client a ComplianceServiceClient. It reads only
// application.clients.compliance.url and sends no credential (ADR-0017).
@AutoConfiguration
@ConditionalOnProperty("application.clients.compliance.url")
@EnableConfigurationProperties(ComplianceServiceClientAutoConfiguration.ClientProperties.class)
public class ComplianceServiceClientAutoConfiguration {

  // The standard's timeouts for a call to another service.
  public static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
  public static final Duration READ_TIMEOUT = Duration.ofSeconds(5);

  @ConfigurationProperties("application.clients.compliance")
  public record ClientProperties(String url) {
  }

  @Bean
  @ConditionalOnMissingBean
  ComplianceServiceClient complianceServiceClient(ClientProperties properties) {
    return new DefaultComplianceServiceClient(DefaultComplianceServiceClient.feignClient(properties.url(),
      CONNECT_TIMEOUT, READ_TIMEOUT));
  }
}
