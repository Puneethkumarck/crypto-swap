package com.cryptoswap.compliance.application.config;

import com.cryptoswap.compliance.domain.screening.model.core.CompliancePolicy;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ComplianceConfiguration {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  CompliancePolicy compliancePolicy(CompliancePolicyProperties properties) {
    return properties.toPolicy();
  }
}
