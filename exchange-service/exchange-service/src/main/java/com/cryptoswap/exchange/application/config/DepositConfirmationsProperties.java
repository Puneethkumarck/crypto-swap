package com.cryptoswap.exchange.application.config;

import com.cryptoswap.exchange.domain.common.model.Asset;
import java.util.Map;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// required: the confirmations each Asset's deposit needs before the Exchange moves on. application.yml reads the
// variables custody-service reads, with its defaults (#18): BTC 2, ETH, USDT and USDC 12. The service does not
// start when an Asset has no count or a count below 1.
@Validated
@ConfigurationProperties("application.deposit-confirmations")
public record DepositConfirmationsProperties(@NotNull Map<Asset, @NotNull @Min(1) Integer> required) {
}
