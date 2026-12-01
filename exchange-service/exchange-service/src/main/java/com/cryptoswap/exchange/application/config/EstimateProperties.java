package com.cryptoswap.exchange.application.config;

import java.math.BigDecimal;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// margin: our Margin as a fraction of the traded amount, such as 0.005. It has no default: the
// service does not start without one (its value is not decided for v1).
@Validated
@ConfigurationProperties("application.estimate")
public record EstimateProperties(
  @NotNull @DecimalMin("0") @DecimalMax(value = "1", inclusive = false) BigDecimal margin) {
}
