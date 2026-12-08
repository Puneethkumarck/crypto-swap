package com.cryptoswap.exchange.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.RequiredConfirmations;
import java.io.IOException;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

// The confirmations each Asset's deposit needs come from the variables custody-service reads, with its defaults
// (#18); the service starts only with a count of at least 1 for every Asset.
class DepositConfirmationsPropertiesIntegrationTest {

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties({DepositConfirmationsProperties.class, ExchangeProperties.class})
  @Import(ExchangeCreationConfiguration.class)
  static class ConfirmationsConfiguration {
  }

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
    .withUserConfiguration(ConfirmationsConfiguration.class)
    .withPropertyValues("application.exchange.deposit-window=PT24H",
      "application.exchange.deposit-address-cooldown=P7D", "application.exchange.holding-move-delay=P7D",
      "application.exchange.late-deposit-window=P7D",
      "application.exchange.creation-timeout=15s", "application.exchange.posting-timeout=PT30M",
      "application.exchange.screening-timeout=PT30M", "application.exchange.sweep-timeout=PT2H",
      "application.exchange.venue-credit-timeout=PT2H",
      "application.exchange.venue-order-timeout=PT30M", "application.exchange.max-venue-orders=5",
      "application.exchange.payout-timeout=PT2H", "application.exchange.refund-timeout=PT2H",
      "application.exchange.approval-threshold=0.02", "application.exchange.approval-timeout=PT24H");

  @Test
  void shouldGiveEachAssetItsConfiguredCount() {
    // given
    var configured = runner.withPropertyValues(counts("2", "20", "12", "12"));
    var expected = new RequiredConfirmations(Map.of(Asset.BTC, 2, Asset.ETH, 20, Asset.USDT, 12, Asset.USDC, 12));

    // when / then
    configured.run(context -> assertThat(context.getBean(RequiredConfirmations.class)).isEqualTo(expected));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-1", "abc"})
  void shouldNotStartWithACountBelowOne(String count) {
    // given
    var configured = runner.withPropertyValues(counts(count, "12", "12", "12"));

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  @Test
  void shouldNotStartWithAnAssetMissing() {
    // given
    var configured = runner.withPropertyValues("application.deposit-confirmations.required.BTC=2",
      "application.deposit-confirmations.required.ETH=12", "application.deposit-confirmations.required.USDT=12");

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  // The base configuration reads custody-service's variables, with its defaults.
  @Test
  void shouldReadCustodyServicesVariablesWithItsDefaults() throws IOException {
    // given
    var expected = Map.of(
      "BTC", "${DEPOSIT_CONFIRMATIONS_BTC:2}",
      "ETH", "${DEPOSIT_CONFIRMATIONS_ETH:12}",
      "USDT", "${DEPOSIT_CONFIRMATIONS_USDT_ERC20:12}",
      "USDC", "${DEPOSIT_CONFIRMATIONS_USDC_ERC20:12}");

    // when
    PropertySource<?> source = new YamlPropertySourceLoader()
      .load("application.yml", new ClassPathResource("application.yml")).getFirst();

    // then
    assertThat(Map.of(
      "BTC", String.valueOf(source.getProperty("application.deposit-confirmations.required.BTC")),
      "ETH", String.valueOf(source.getProperty("application.deposit-confirmations.required.ETH")),
      "USDT", String.valueOf(source.getProperty("application.deposit-confirmations.required.USDT")),
      "USDC", String.valueOf(source.getProperty("application.deposit-confirmations.required.USDC"))))
      .isEqualTo(expected);
  }

  private static String[] counts(String btc, String eth, String usdt, String usdc) {
    return new String[]{"application.deposit-confirmations.required.BTC=" + btc,
      "application.deposit-confirmations.required.ETH=" + eth,
      "application.deposit-confirmations.required.USDT=" + usdt,
      "application.deposit-confirmations.required.USDC=" + usdc};
  }
}
