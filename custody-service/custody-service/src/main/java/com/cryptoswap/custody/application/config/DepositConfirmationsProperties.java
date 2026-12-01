package com.cryptoswap.custody.application.config;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

// required: the confirmations each Asset's deposit needs; exchange-service is to wait for the same
// values (#18). application.yml gives the decided defaults (#3): BTC 2, ETH, USDT and USDC 12.
@ConfigurationProperties("application.deposit-confirmations")
public record DepositConfirmationsProperties(Map<Asset, Integer> required) {
}
