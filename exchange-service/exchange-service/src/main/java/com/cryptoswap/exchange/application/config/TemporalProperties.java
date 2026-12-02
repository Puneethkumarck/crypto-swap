package com.cryptoswap.exchange.application.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// Where exchange-service's Temporal worker and client connect (ADR-0005, ADR-0024): the frontend's
// host:port, the namespace, and the task queue the Exchange Workflow runs on.
@Validated
@ConfigurationProperties("application.temporal")
public record TemporalProperties(@NotBlank String target, @NotBlank String namespace, @NotBlank String taskQueue) {
}
