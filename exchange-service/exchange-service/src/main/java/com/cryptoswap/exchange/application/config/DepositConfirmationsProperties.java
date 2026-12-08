package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.common.model.Asset;
import java.util.Map;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("application.deposit-confirmations")
public record DepositConfirmationsProperties(@NotNull Map<Asset, @NotNull @Min(1) Integer> required) {
}
