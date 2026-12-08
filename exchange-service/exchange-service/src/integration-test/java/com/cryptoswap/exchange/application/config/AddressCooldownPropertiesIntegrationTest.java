package com.cryptoswap.exchange.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.exchange.model.core.AddressCooldown;
import java.io.IOException;
import java.time.Duration;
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

// The Deposit Address cooldown comes from EXCHANGE_DEPOSIT_ADDRESS_COOLDOWN, 7 days by default (#33); the service
// starts only with a positive one.
class AddressCooldownPropertiesIntegrationTest {

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties({DepositConfirmationsProperties.class, ExchangeProperties.class})
  @Import(ExchangeCreationConfiguration.class)
  static class CooldownConfiguration {
  }

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
    .withUserConfiguration(CooldownConfiguration.class)
    .withPropertyValues("application.exchange.deposit-window=PT24H", "application.exchange.late-deposit-window=P7D",
      "application.exchange.creation-timeout=15s",
      "application.exchange.posting-timeout=PT30M", "application.exchange.screening-timeout=PT30M",
      "application.exchange.sweep-timeout=PT2H", "application.exchange.venue-credit-timeout=PT2H",
      "application.exchange.venue-order-timeout=PT30M", "application.exchange.max-venue-orders=5",
      "application.exchange.payout-timeout=PT2H", "application.exchange.refund-timeout=PT2H",
      "application.exchange.approval-threshold=0.02", "application.exchange.approval-timeout=PT24H",
      "application.exchange.holding-move-delay=P7D",
      "application.deposit-confirmations.required.BTC=2", "application.deposit-confirmations.required.ETH=12",
      "application.deposit-confirmations.required.USDT=12", "application.deposit-confirmations.required.USDC=12");

  @Test
  void shouldGiveTheConfiguredCooldown() {
    // given
    var configured = runner.withPropertyValues("application.exchange.deposit-address-cooldown=P3D");

    // when / then
    configured.run(context -> assertThat(context.getBean(AddressCooldown.class))
      .isEqualTo(new AddressCooldown(Duration.ofDays(3))));
  }

  @ParameterizedTest
  @ValueSource(strings = {"PT0S", "-PT1H"})
  void shouldNotStartWithACooldownThatIsNotPositive(String cooldown) {
    // given
    var configured = runner.withPropertyValues("application.exchange.deposit-address-cooldown=" + cooldown);

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  @Test
  void shouldNotStartWithoutACooldown() {
    // when / then
    runner.run(context -> assertThat(context).hasFailed());
  }

  @Test
  void shouldReadTheVariableWithASevenDayDefault() throws IOException {
    // when
    PropertySource<?> source = new YamlPropertySourceLoader()
      .load("application.yml", new ClassPathResource("application.yml")).getFirst();

    // then
    assertThat(String.valueOf(source.getProperty("application.exchange.deposit-address-cooldown")))
      .isEqualTo("${EXCHANGE_DEPOSIT_ADDRESS_COOLDOWN:P7D}");
  }
}
