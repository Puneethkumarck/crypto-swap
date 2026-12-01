package com.cryptoswap.custody.application.config;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

// required: the confirmations each Asset's deposit needs, the same values exchange-service waits
// for (#18). They have no default: the counts are not decided yet (#3).
@ConfigurationProperties("application.deposit-confirmations")
public record DepositConfirmationsProperties(Map<Asset, Integer> required) {
}
