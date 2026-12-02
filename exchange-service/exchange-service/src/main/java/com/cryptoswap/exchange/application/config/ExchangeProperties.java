package com.cryptoswap.exchange.application.config;

import java.time.Duration;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// deposit-window: how long a Guest has to send the deposit after creating an Exchange (24 hours by
// default; #3, story 77). creation-timeout: the budget one creation answers within, a 503 past it; it
// stays below exchange-service-client's read timeout, so a caller gets the 503 rather than its own
// timeout. screening-timeout: how long the Exchange Workflow waits for a deposit screening decision before the
// Exchange stops for an operator (ADR-0024); ScreeningTimeout refuses one that is not positive.
@Validated
@ConfigurationProperties("application.exchange")
public record ExchangeProperties(
  @NotNull Duration depositWindow,
  @NotNull Duration creationTimeout,
  @NotNull Duration screeningTimeout) {
}
