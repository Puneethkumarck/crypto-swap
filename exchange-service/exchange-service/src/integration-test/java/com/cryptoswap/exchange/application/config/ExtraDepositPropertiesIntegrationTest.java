package com.cryptoswap.exchange.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.common.model.Asset;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDepositMinimums;
import java.io.IOException;
import java.math.BigDecimal;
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

class ExtraDepositPropertiesIntegrationTest {

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties(ExtraDepositProperties.class)
  @Import(ExtraDepositConfiguration.class)
  static class MinimumsConfiguration {
  }

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
    .withUserConfiguration(MinimumsConfiguration.class);

  private static String[] minimums(String btc, String eth, String usdt, String usdc) {
    return new String[]{"application.extra-deposits.minimum-return.BTC=" + btc,
      "application.extra-deposits.minimum-return.ETH=" + eth,
      "application.extra-deposits.minimum-return.USDT=" + usdt,
      "application.extra-deposits.minimum-return.USDC=" + usdc};
  }

  @Test
  void shouldGiveEachAssetItsConfiguredMinimum() {
    // given
    var configured = runner.withPropertyValues(minimums("0.0005", "0.005", "20", "20"));
    var expected = new ExtraDepositMinimums(Map.of(Asset.BTC, new BigDecimal("0.0005"), Asset.ETH,
      new BigDecimal("0.005"), Asset.USDT, new BigDecimal("20"), Asset.USDC, new BigDecimal("20")));

    // when / then
    configured.run(context -> assertThat(context.getBean(ExtraDepositMinimums.class)).isEqualTo(expected));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-1", "abc"})
  void shouldNotStartWithAMinimumNotPositive(String minimum) {
    // given
    var configured = runner.withPropertyValues(minimums(minimum, "0.005", "20", "20"));

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  @Test
  void shouldNotStartWithNoMinimums() {
    // when / then
    runner.run(context -> assertThat(context).hasFailed());
  }

  @Test
  void shouldNotStartWithAnAssetMissing() {
    // given
    var configured = runner.withPropertyValues("application.extra-deposits.minimum-return.BTC=0.0005");

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  @Test
  void shouldReadTheVariablesWithTheirDefaults() throws IOException {
    // given
    var expected = Map.of(
      "BTC", "${EXTRA_DEPOSIT_MINIMUM_RETURN_BTC:0.0005}",
      "ETH", "${EXTRA_DEPOSIT_MINIMUM_RETURN_ETH:0.005}",
      "USDT", "${EXTRA_DEPOSIT_MINIMUM_RETURN_USDT_ERC20:20}",
      "USDC", "${EXTRA_DEPOSIT_MINIMUM_RETURN_USDC_ERC20:20}");

    // when
    PropertySource<?> source = new YamlPropertySourceLoader()
      .load("application.yml", new ClassPathResource("application.yml")).getFirst();

    // then
    assertThat(Map.of(
      "BTC", String.valueOf(source.getProperty("application.extra-deposits.minimum-return.BTC")),
      "ETH", String.valueOf(source.getProperty("application.extra-deposits.minimum-return.ETH")),
      "USDT", String.valueOf(source.getProperty("application.extra-deposits.minimum-return.USDT")),
      "USDC", String.valueOf(source.getProperty("application.extra-deposits.minimum-return.USDC"))))
      .isEqualTo(expected);
  }
}
