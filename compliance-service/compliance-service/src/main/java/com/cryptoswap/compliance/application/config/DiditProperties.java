package com.cryptoswap.compliance.application.config;

import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

// The Didit wallet screening API. Its timeouts and API key header are Feign client settings
// (spring.cloud.openfeign.client.config.didit).
@ConfigurationProperties("application.clients.didit")
public record DiditProperties(
  String url,
  @DefaultValue({
    "HIGH", "CRITICAL"}) Set<String> flaggedSeverities) {
}
