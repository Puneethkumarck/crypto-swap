package com.cryptoswap.custody.application.config;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.DepositAddressPoolQueryHandler;
import com.cryptoswap.custody.domain.depositaddress.model.core.DepositAddressPool;
import com.cryptoswap.custody.domain.depositaddress.model.core.PoolLowLevels;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import java.util.function.ToDoubleFunction;
import org.springframework.stereotype.Component;

// Per Asset, how many more Exchanges can be given a Deposit Address now, and 1 while that is below the Asset's low
// level (#46). Each is read from the database when scraped, so every instance reports the same; an alert fires on
// deposit.address.pool.low. A read that fails reports NaN rather than failing the scrape.
@Slf4j
@Component
class DepositAddressPoolGauges {

  static final String REMAINING = "deposit.address.pool.remaining";
  static final String LOW = "deposit.address.pool.low";

  private final DepositAddressPoolQueryHandler pools;

  DepositAddressPoolGauges(DepositAddressPoolQueryHandler pools, PoolLowLevels lowLevels, MeterRegistry registry) {
    this.pools = pools;
    for (var asset : Asset.values()) {
      Gauge.builder(REMAINING, asset, read(DepositAddressPool::remaining))
        .description("How many more Exchanges can be given a Deposit Address of the Asset now")
        .tag("asset", asset.name())
        .register(registry);
      Gauge.builder(LOW, asset, read(pool -> lowLevels.isLow(pool) ? 1 : 0))
        .description("1 while the Asset's Deposit Address pool is below its low level")
        .tag("asset", asset.name())
        .register(registry);
    }
  }

  private ToDoubleFunction<Asset> read(ToDoubleFunction<DepositAddressPool> value) {
    return asset -> {
      try {
        return value.applyAsDouble(pools.poolOf(asset));
      } catch (RuntimeException e) {
        log.warn("Could not read the Deposit Address pool for its gauges asset={}", asset, e);
        return Double.NaN;
      }
    };
  }
}
