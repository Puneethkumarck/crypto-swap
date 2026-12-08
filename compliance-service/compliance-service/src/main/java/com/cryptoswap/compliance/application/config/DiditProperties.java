package com.cryptoswap.compliance.application.config;

import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("application.clients.didit")
public record DiditProperties(
  String url,
  @DefaultValue({
    "HIGH", "CRITICAL"}) Set<String> flaggedSeverities) {
}
