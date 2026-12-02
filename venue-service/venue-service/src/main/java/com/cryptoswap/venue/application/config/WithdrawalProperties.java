package com.cryptoswap.venue.application.config;

import java.time.Duration;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// claim: how long a delivery holds a withdrawal while it asks the Venue about it, and how long it
// keeps it after a send whose outcome is unknown (ADR-0022).
@Validated
@ConfigurationProperties("application.withdrawal")
public record WithdrawalProperties(@NotNull Duration claim) {
}
