package com.cryptoswap.custody.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.custody.domain.common.model.Asset;
import com.cryptoswap.custody.domain.webhook.model.core.ConfirmationThresholds;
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

// The required confirmations as application.yml binds them from the DEPOSIT_CONFIRMATIONS_*
// environment variables, given here through a property source of the same kind.
class DepositConfirmationsPropertiesTest {

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withInitializer(new ConfigDataApplicationContextInitializer())
    .withUserConfiguration(Thresholds.class);

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties({DepositConfirmationsProperties.class, DepositAddressPoolProperties.class,
    TransferProperties.class})
  @Import(DomainConfiguration.class)
  static class Thresholds {
  }

  private ApplicationContextRunner withEnvironment(String name, String value) {
    return runner.withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
      new SystemEnvironmentPropertySource("test-environment", Map.<String, Object>of(name, value))));
  }

  @Test
  void shouldRequireTheDecidedCountsByDefault() {
    // when / then
    runner.run(context -> assertThat(context.getBean(ConfirmationThresholds.class)).isEqualTo(
      new ConfirmationThresholds(Map.of(Asset.BTC, 2, Asset.ETH, 12, Asset.USDT_ERC20, 12, Asset.USDC_ERC20, 12))));
  }

  @Test
  void shouldOverrideOnlyBitcoinsCount() {
    // when / then
    withEnvironment("DEPOSIT_CONFIRMATIONS_BTC", "3")
      .run(context -> assertThat(context.getBean(ConfirmationThresholds.class)).isEqualTo(
        new ConfirmationThresholds(Map.of(Asset.BTC, 3, Asset.ETH, 12, Asset.USDT_ERC20, 12, Asset.USDC_ERC20, 12))));
  }

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
    "''  | No required confirmations for [ETH]",
    "-1  | The required confirmations of ETH are negative: -1"})
  void shouldRefuseToStartWithAnEmptyOrNegativeCount(String count, String reason) {
    // when / then
    withEnvironment("DEPOSIT_CONFIRMATIONS_ETH", count)
      .run(context -> assertThat(context).hasFailed().getFailure().rootCause()
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessage(reason));
  }
}
