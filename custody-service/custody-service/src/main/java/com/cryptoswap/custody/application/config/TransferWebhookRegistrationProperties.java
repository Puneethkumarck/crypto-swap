package com.cryptoswap.custody.application.config;

import java.time.Duration;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// How custody-service registers the custody vendor's transfer webhooks after start-up. enabled:
// whether it does at all. A failed attempt is tried again after a backoff that starts at
// initialBackoff, grows by multiplier and stops growing at maxBackoff, until maxAttempts.
@Validated
@ConfigurationProperties("application.transfer-webhooks.registration")
public record TransferWebhookRegistrationProperties(
  boolean enabled,
  @Positive int maxAttempts,
  @NotNull Duration initialBackoff,
  @DecimalMin("1.0") double multiplier,
  @NotNull Duration maxBackoff) {
}
