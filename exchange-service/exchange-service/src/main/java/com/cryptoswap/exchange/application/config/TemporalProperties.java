package com.cryptoswap.exchange.application.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("application.temporal")
public record TemporalProperties(@NotBlank String target, @NotBlank String namespace, @NotBlank String taskQueue) {
}
