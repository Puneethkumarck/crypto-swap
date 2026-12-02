package com.cryptoswap.exchange.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningTimeout;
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
import org.springframework.core.io.ClassPathResource;

// How long the Exchange Workflow waits for a deposit screening decision is configuration (ADR-0024), 30 minutes by
// default; the service starts only with a positive timeout.
class ScreeningTimeoutPropertiesIntegrationTest {

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties({DepositConfirmationsProperties.class, ExchangeProperties.class})
  @Import(ExchangeCreationConfiguration.class)
  static class TimeoutConfiguration {
  }

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
    .withUserConfiguration(TimeoutConfiguration.class)
    .withPropertyValues("application.exchange.deposit-window=PT24H", "application.exchange.creation-timeout=15s",
      "application.deposit-confirmations.required.BTC=2", "application.deposit-confirmations.required.ETH=12",
      "application.deposit-confirmations.required.USDT=12", "application.deposit-confirmations.required.USDC=12");

  @Test
  void shouldWaitTheConfiguredTimeout() {
    // given
    var configured = runner.withPropertyValues("application.exchange.screening-timeout=PT45M");

    // when / then
    configured.run(context -> assertThat(context.getBean(ScreeningTimeout.class))
      .isEqualTo(new ScreeningTimeout(Duration.ofMinutes(45))));
  }

  @ParameterizedTest
  @ValueSource(strings = {"PT0S", "-PT1M", "abc"})
  void shouldNotStartWithATimeoutThatIsNotPositive(String timeout) {
    // given
    var configured = runner.withPropertyValues("application.exchange.screening-timeout=" + timeout);

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  @Test
  void shouldNotStartWithoutATimeout() {
    // when / then
    runner.run(context -> assertThat(context).hasFailed());
  }

  @Test
  void shouldReadTheVariableWithItsDefault() throws IOException {
    // when
    var source = new YamlPropertySourceLoader().load("application.yml", new ClassPathResource("application.yml"))
      .getFirst();

    // then
    assertThat(String.valueOf(source.getProperty("application.exchange.screening-timeout")))
      .isEqualTo("${EXCHANGE_SCREENING_TIMEOUT:PT30M}");
  }
}
