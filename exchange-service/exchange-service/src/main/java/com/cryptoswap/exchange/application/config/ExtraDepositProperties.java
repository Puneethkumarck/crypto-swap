package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.common.model.Asset;
import java.math.BigDecimal;
import java.util.Map;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("application.extra-deposits")
public record ExtraDepositProperties(@NotNull Map<Asset, @NotNull @Positive BigDecimal> minimumReturn) {
}
