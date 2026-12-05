package com.cryptoswap.custody.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.depositaddress.model.core.PoolLowLevels;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.SystemEnvironmentPropertySource;

// The pools' low levels as application.yml binds them from the DEPOSIT_ADDRESS_POOL_LOW_LEVEL_* environment variables
// (#46), given here through a property source of the same kind.
class DepositAddressPoolPropertiesTest {

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withInitializer(new ConfigDataApplicationContextInitializer())
    .withUserConfiguration(Pools.class);

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties({DepositConfirmationsProperties.class, DepositAddressPoolProperties.class,
    TransferProperties.class})
  @Import(DomainConfiguration.class)
  static class Pools {
  }

  private ApplicationContextRunner withEnvironment(String name, String value) {
    return runner.withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
      new SystemEnvironmentPropertySource("test-environment", Map.<String, Object>of(name, value))));
  }

  @Test
  void shouldAlertBelowTenByDefault() {
    // when / then
    runner.run(context -> assertThat(context.getBean(PoolLowLevels.class)).isEqualTo(
      new PoolLowLevels(Map.of(Asset.BTC, 10, Asset.ETH, 10, Asset.USDT_ERC20, 10, Asset.USDC_ERC20, 10))));
  }

  @Test
  void shouldOverrideOnlyOneAssetsLevel() {
    // when / then
    withEnvironment("DEPOSIT_ADDRESS_POOL_LOW_LEVEL_ETH", "0")
      .run(context -> assertThat(context.getBean(PoolLowLevels.class)).isEqualTo(
        new PoolLowLevels(Map.of(Asset.BTC, 10, Asset.ETH, 0, Asset.USDT_ERC20, 10, Asset.USDC_ERC20, 10))));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
    "''  | No Deposit Address pool low level for [ETH]",
    "-1  | The ETH pool low level is negative: -1",
    "101 | The ETH pool low level 101 is above its capacity 100"})
  void shouldRefuseToStartWithALevelOutsideItsRange(String level, String reason) {
    // when / then
    withEnvironment("DEPOSIT_ADDRESS_POOL_LOW_LEVEL_ETH", level)
      .run(context -> assertThat(context).hasFailed().getFailure().rootCause()
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage(reason));
  }
}
