package com.cryptoswap.venue.application.config;

import java.time.Duration;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// claim: how long a delivery holds a Venue Order while it asks the Venue about it (ADR-0022).
@Validated
@ConfigurationProperties("application.venue-order")
public record VenueOrderProperties(@NotNull Duration claim) {
}
