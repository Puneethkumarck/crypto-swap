package com.cryptoswap.exchange.application.config;

import java.math.BigDecimal;
import java.time.Duration;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("application.exchange")
public record ExchangeProperties(
  @NotNull Duration depositWindow,
  @NotNull Duration lateDepositWindow,
  @NotNull Duration creationTimeout,
  @NotNull Duration postingTimeout,
  @NotNull Duration screeningTimeout,
  @NotNull Duration sweepTimeout,
  @NotNull Duration venueCreditTimeout,
  @NotNull Duration venueOrderTimeout,
  @NotNull Integer maxVenueOrders,
  @NotNull Duration payoutTimeout,
  @NotNull Duration refundTimeout,
  @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax(value = "1", inclusive = false) BigDecimal approvalThreshold,
  @NotNull Duration approvalTimeout,
  @NotNull Duration depositAddressCooldown,
  @NotNull Duration holdingMoveDelay) {
}
