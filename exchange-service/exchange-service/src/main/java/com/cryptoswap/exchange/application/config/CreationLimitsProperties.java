package com.cryptoswap.exchange.application.config;

import java.time.Duration;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// The limits on creating Exchanges per IP address (#46, ADR-0027). ip-key-secret: the HMAC key an address is hashed
// under, at least 32 characters (IpKeyHasher refuses a shorter one); changing it starts every limit afresh.
// rate.max-attempts within rate.window: the creation attempts one IP key may make. max-open-unfunded: how many
// Exchanges one IP key may have waiting for their first deposit. CreationLimits refuses values out of range.
@Validated
@ConfigurationProperties("application.creation-limits")
public record CreationLimitsProperties(
  @NotNull String ipKeySecret,
  @Valid @NotNull Rate rate,
  @NotNull Integer maxOpenUnfunded) {

  public record Rate(@NotNull Integer maxAttempts, @NotNull Duration window) {
  }

  // Never the secret.
  @Override
  public String toString() {
    return "CreationLimitsProperties[ipKeySecret=hidden, rate=%s, maxOpenUnfunded=%d]".formatted(rate,
      maxOpenUnfunded);
  }
}
