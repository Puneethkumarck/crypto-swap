package com.cryptoswap.custody.application.config;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("application.deposit-address-pool")
public record DepositAddressPoolProperties(Map<Asset, Integer> capacity) {
}
