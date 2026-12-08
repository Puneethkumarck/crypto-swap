package com.cryptoswap.exchange.application.config;

import java.time.Duration;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("application.creation-limits")
public record CreationLimitsProperties(
  @NotNull String ipKeySecret,
  @Valid @NotNull Rate rate,
  @NotNull Integer maxOpenUnfunded) {

  public record Rate(@NotNull Integer maxAttempts, @NotNull Duration window) {
  }

  @Override
  public String toString() {
    return "CreationLimitsProperties[ipKeySecret=hidden, rate=%s, maxOpenUnfunded=%d]".formatted(rate,
      maxOpenUnfunded);
  }
}
