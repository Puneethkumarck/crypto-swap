package com.cryptoswap.venue.application.config;

import java.time.Duration;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("application.venue-order")
public record VenueOrderProperties(@NotNull Duration claim) {
}
