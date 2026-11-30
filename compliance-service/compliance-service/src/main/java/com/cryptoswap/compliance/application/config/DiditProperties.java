package com.cryptoswap.compliance.application.config;

import java.time.Duration;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("application.didit")
public record DiditProperties(
  String baseUrl,
  String apiKey,
  @DefaultValue("2s") Duration connectTimeout,
  @DefaultValue("5s") Duration readTimeout,
  @DefaultValue({
    "HIGH", "CRITICAL"}) Set<String> flaggedSeverities) {
}
