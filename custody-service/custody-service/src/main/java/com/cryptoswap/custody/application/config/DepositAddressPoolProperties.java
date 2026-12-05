package com.cryptoswap.custody.application.config;

import com.cryptoswap.custody.domain.common.model.Asset;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

// capacity: slots per Asset. low-level: below how many remaining addresses an Asset's pool alerts (#46).
// claim: how long a reservation is its request's while that request asks the custody vendor. poll-interval: how
// often a request for the same Exchange looks again.
@ConfigurationProperties("application.deposit-address-pool")
public record DepositAddressPoolProperties(Map<Asset, Integer> capacity, Map<Asset, Integer> lowLevel, Duration claim,
  Duration pollInterval) {
}
