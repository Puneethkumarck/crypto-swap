package com.cryptoswap.custody.application.config;

import java.time.Duration;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// claim: how long a delivery holds a transfer while it asks the custody vendor about it.
@Validated
@ConfigurationProperties("application.transfer")
public record TransferProperties(@NotNull Duration claim) {
}
