package com.cryptoswap.exchange.application.config;

import java.math.BigDecimal;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("application.estimate")
public record EstimateProperties(
  @NotNull @DecimalMin("0") @DecimalMax(value = "1", inclusive = false) BigDecimal margin) {
}
