package com.cryptoswap.exchange.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.exchange.model.core.PostingTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningTimeout;
import java.io.IOException;
import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;

// How long the Exchange Workflow waits for ledger-service's Posting result and for a deposit screening decision is
// configuration (ADR-0024), 30 minutes each by default; the service starts only with positive timeouts.
class ResultTimeoutPropertiesIntegrationTest {

  private static final String POSTING_TIMEOUT = "application.exchange.posting-timeout";
  private static final String SCREENING_TIMEOUT = "application.exchange.screening-timeout";

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties({DepositConfirmationsProperties.class, ExchangeProperties.class})
  @Import(ExchangeCreationConfiguration.class)
  static class TimeoutConfiguration {
  }

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
    .withUserConfiguration(TimeoutConfiguration.class)
    .withPropertyValues("application.exchange.deposit-window=PT24H", "application.exchange.late-deposit-window=P7D",
      "application.exchange.creation-timeout=15s",
      "application.deposit-confirmations.required.BTC=2", "application.deposit-confirmations.required.ETH=12",
      "application.deposit-confirmations.required.USDT=12", "application.deposit-confirmations.required.USDC=12");

  @Test
  void shouldWaitTheConfiguredTimeouts() {
    // given
    var configured = runner.withPropertyValues(POSTING_TIMEOUT + "=PT10M", SCREENING_TIMEOUT + "=PT45M");

    // when / then
    configured.run(context -> {
      assertThat(context.getBean(PostingTimeout.class)).isEqualTo(new PostingTimeout(Duration.ofMinutes(10)));
      assertThat(context.getBean(ScreeningTimeout.class)).isEqualTo(new ScreeningTimeout(Duration.ofMinutes(45)));
    });
  }

  @ParameterizedTest
  @MethodSource("timeoutsThatAreNotPositive")
  void shouldNotStartWithATimeoutThatIsNotPositive(String property, String timeout) {
    // given
    var configured = runner.withPropertyValues(POSTING_TIMEOUT + "=PT30M", SCREENING_TIMEOUT + "=PT30M",
      property + "=" + timeout);

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  @ParameterizedTest
  @MethodSource("eachTimeout")
  void shouldNotStartWithoutATimeout(String property, String other) {
    // given
    var configured = runner.withPropertyValues(other + "=PT30M");

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  @ParameterizedTest
  @MethodSource("eachVariable")
  void shouldReadTheVariableWithItsDefault(String property, String expected) throws IOException {
    // when
    var source = new YamlPropertySourceLoader().load("application.yml", new ClassPathResource("application.yml"))
      .getFirst();

    // then
    assertThat(String.valueOf(source.getProperty(property))).isEqualTo(expected);
  }

  static Stream<Arguments> timeoutsThatAreNotPositive() {
    return Stream.of(POSTING_TIMEOUT, SCREENING_TIMEOUT)
      .flatMap(property -> Stream.of("PT0S", "-PT1M", "abc").map(timeout -> Arguments.of(property, timeout)));
  }

  static Stream<Arguments> eachTimeout() {
    return Stream.of(Arguments.of(POSTING_TIMEOUT, SCREENING_TIMEOUT),
      Arguments.of(SCREENING_TIMEOUT, POSTING_TIMEOUT));
  }

  static Stream<Arguments> eachVariable() {
    return Stream.of(Arguments.of(POSTING_TIMEOUT, "${EXCHANGE_POSTING_TIMEOUT:PT30M}"),
      Arguments.of(SCREENING_TIMEOUT, "${EXCHANGE_SCREENING_TIMEOUT:PT30M}"));
  }
}
