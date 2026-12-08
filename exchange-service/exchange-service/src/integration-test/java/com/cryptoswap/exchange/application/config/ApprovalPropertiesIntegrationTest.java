package com.cryptoswap.exchange.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalThreshold;
import com.cryptoswap.exchange.domain.exchange.model.core.ApprovalTimeout;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;

// The drift threshold and the answer timeout of Awaiting Approval are configuration (#3, story 77; #32): 0.02 and 24
// hours by default, and the service starts only with a threshold above 0 and below 1 and a positive timeout.
class ApprovalPropertiesIntegrationTest {

  private static final String THRESHOLD = "application.exchange.approval-threshold";
  private static final String TIMEOUT = "application.exchange.approval-timeout";

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties({DepositConfirmationsProperties.class, ExchangeProperties.class})
  @Import(ExchangeCreationConfiguration.class)
  static class ApprovalConfiguration {
  }

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
    .withUserConfiguration(ApprovalConfiguration.class)
    .withPropertyValues("application.exchange.deposit-window=PT24H",
      "application.exchange.deposit-address-cooldown=P7D", "application.exchange.holding-move-delay=P7D",
      "application.exchange.late-deposit-window=P7D",
      "application.exchange.creation-timeout=15s", "application.exchange.posting-timeout=PT30M",
      "application.exchange.screening-timeout=PT30M", "application.exchange.sweep-timeout=PT2H",
      "application.exchange.venue-credit-timeout=PT2H", "application.exchange.venue-order-timeout=PT30M",
      "application.exchange.max-venue-orders=5", "application.exchange.payout-timeout=PT2H",
      "application.exchange.refund-timeout=PT2H",
      "application.deposit-confirmations.required.BTC=2", "application.deposit-confirmations.required.ETH=12",
      "application.deposit-confirmations.required.USDT=12", "application.deposit-confirmations.required.USDC=12");

  @Test
  void shouldUseTheConfiguredThresholdAndTimeout() {
    // given
    var configured = runner.withPropertyValues(THRESHOLD + "=0.05", TIMEOUT + "=PT12H");

    // when / then
    configured.run(context -> {
      assertThat(context.getBean(ApprovalThreshold.class)).isEqualTo(new ApprovalThreshold(new BigDecimal("0.05")));
      assertThat(context.getBean(ApprovalTimeout.class)).isEqualTo(new ApprovalTimeout(Duration.ofHours(12)));
    });
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-0.01", "1", "1.5", "abc", ""})
  void shouldNotStartWithAThresholdOutsideItsBounds(String threshold) {
    // given
    var configured = runner.withPropertyValues(THRESHOLD + "=" + threshold, TIMEOUT + "=PT24H");

    // when / then
    configured.run(context -> assertThat(context.getStartupFailure()).hasStackTraceContaining("approval"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"PT0S", "-PT1M", "abc"})
  void shouldNotStartWithATimeoutThatIsNotPositive(String timeout) {
    // given
    var configured = runner.withPropertyValues(THRESHOLD + "=0.02", TIMEOUT + "=" + timeout);

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  @ParameterizedTest
  @CsvSource({"approvalThreshold, " + TIMEOUT + "=PT24H", "approvalTimeout, " + THRESHOLD + "=0.02"})
  void shouldNotStartWithoutEither(String absent, String present) {
    // given
    var configured = runner.withPropertyValues(present);

    // when / then
    configured.run(context -> assertThat(context.getStartupFailure()).hasStackTraceContaining(absent));
  }

  @ParameterizedTest
  @CsvSource({THRESHOLD + ", ${EXCHANGE_APPROVAL_THRESHOLD:0.02}", TIMEOUT + ", ${EXCHANGE_APPROVAL_TIMEOUT:PT24H}"})
  void shouldReadTheVariableWithItsDefault(String property, String expected) throws IOException {
    // when
    var source = new YamlPropertySourceLoader().load("application.yml", new ClassPathResource("application.yml"))
      .getFirst();

    // then
    assertThat(String.valueOf(source.getProperty(property))).isEqualTo(expected);
  }
}
