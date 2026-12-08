package com.cryptoswap.exchange.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.cryptoswap.exchange.domain.exchange.model.core.PayoutTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.RefundTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.SweepTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueCreditTimeout;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderCap;
import com.cryptoswap.exchange.domain.exchange.model.core.VenueOrderTimeout;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;

// How long the Exchange Workflow waits for ledger-service's Posting result, a deposit screening decision, the sweep's
// result, the Venue's credit, a Venue Order's result, the payout's result and the refund's result is configuration
// (ADR-0024): 30 minutes, 30 minutes, 2 hours, 2 hours, 30 minutes, 2 hours and 2 hours by default, and the service
// starts only with positive timeouts. So is the most Venue Orders
// an Exchange places (#26): 5 by default, and between 1 and 99.
class ResultTimeoutPropertiesIntegrationTest {

  private static final String POSTING_TIMEOUT = "application.exchange.posting-timeout";
  private static final String SCREENING_TIMEOUT = "application.exchange.screening-timeout";
  private static final String SWEEP_TIMEOUT = "application.exchange.sweep-timeout";
  private static final String VENUE_CREDIT_TIMEOUT = "application.exchange.venue-credit-timeout";
  private static final String VENUE_ORDER_TIMEOUT = "application.exchange.venue-order-timeout";
  private static final String PAYOUT_TIMEOUT = "application.exchange.payout-timeout";
  private static final String REFUND_TIMEOUT = "application.exchange.refund-timeout";
  private static final String MAX_VENUE_ORDERS = "application.exchange.max-venue-orders";
  private static final List<String> TIMEOUTS = List.of(POSTING_TIMEOUT, SCREENING_TIMEOUT, SWEEP_TIMEOUT,
    VENUE_CREDIT_TIMEOUT, VENUE_ORDER_TIMEOUT, PAYOUT_TIMEOUT, REFUND_TIMEOUT);

  @Configuration(proxyBeanMethods = false)
  @EnableConfigurationProperties({DepositConfirmationsProperties.class, ExchangeProperties.class})
  @Import(ExchangeCreationConfiguration.class)
  static class TimeoutConfiguration {
  }

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
    .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
    .withUserConfiguration(TimeoutConfiguration.class)
    .withPropertyValues("application.exchange.deposit-window=PT24H",
      "application.exchange.deposit-address-cooldown=P7D", "application.exchange.holding-move-delay=P7D",
      "application.exchange.late-deposit-window=P7D",
      "application.exchange.creation-timeout=15s",
      "application.deposit-confirmations.required.BTC=2", "application.deposit-confirmations.required.ETH=12",
      "application.deposit-confirmations.required.USDT=12", "application.deposit-confirmations.required.USDC=12",
      MAX_VENUE_ORDERS + "=5", "application.exchange.approval-threshold=0.02",
      "application.exchange.approval-timeout=PT24H");

  @Test
  void shouldWaitTheConfiguredTimeouts() {
    // given
    var configured = runner.withPropertyValues(POSTING_TIMEOUT + "=PT10M", SCREENING_TIMEOUT + "=PT45M",
      SWEEP_TIMEOUT + "=PT3H", VENUE_CREDIT_TIMEOUT + "=PT4H", VENUE_ORDER_TIMEOUT + "=PT20M",
      PAYOUT_TIMEOUT + "=PT5H", REFUND_TIMEOUT + "=PT6H");

    // when / then
    configured.run(context -> {
      assertThat(context.getBean(PostingTimeout.class)).isEqualTo(new PostingTimeout(Duration.ofMinutes(10)));
      assertThat(context.getBean(ScreeningTimeout.class)).isEqualTo(new ScreeningTimeout(Duration.ofMinutes(45)));
      assertThat(context.getBean(SweepTimeout.class)).isEqualTo(new SweepTimeout(Duration.ofHours(3)));
      assertThat(context.getBean(VenueCreditTimeout.class))
        .isEqualTo(new VenueCreditTimeout(Duration.ofHours(4)));
      assertThat(context.getBean(VenueOrderTimeout.class)).isEqualTo(new VenueOrderTimeout(Duration.ofMinutes(20)));
      assertThat(context.getBean(PayoutTimeout.class)).isEqualTo(new PayoutTimeout(Duration.ofHours(5)));
      assertThat(context.getBean(RefundTimeout.class)).isEqualTo(new RefundTimeout(Duration.ofHours(6)));
    });
  }

  @ParameterizedTest
  @MethodSource("timeoutsThatAreNotPositive")
  void shouldNotStartWithATimeoutThatIsNotPositive(String property, String timeout) {
    // given
    var configured = runner.withPropertyValues(allTimeoutsBut(property))
      .withPropertyValues(property + "=" + timeout);

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  @ParameterizedTest
  @MethodSource("eachTimeout")
  void shouldNotStartWithoutATimeout(String property) {
    // given
    var configured = runner.withPropertyValues(allTimeoutsBut(property));

    // when / then
    configured.run(context -> assertThat(context).hasFailed());
  }

  @Test
  void shouldCapTheVenueOrdersAtTheConfiguredNumber() {
    // given
    var configured = runner.withPropertyValues(allTimeoutsBut("")).withPropertyValues(MAX_VENUE_ORDERS + "=3");

    // when / then
    configured.run(context -> assertThat(context.getBean(VenueOrderCap.class)).isEqualTo(new VenueOrderCap(3)));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "100", "-1", "abc", ""})
  void shouldNotStartWithACapOutsideItsBounds(String cap) {
    // given
    var configured = runner.withPropertyValues(allTimeoutsBut("")).withPropertyValues(MAX_VENUE_ORDERS + "=" + cap);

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
    return TIMEOUTS.stream()
      .flatMap(property -> Stream.of("PT0S", "-PT1M", "abc").map(timeout -> Arguments.of(property, timeout)));
  }

  static Stream<String> eachTimeout() {
    return TIMEOUTS.stream();
  }

  // Every timeout but the one named, each at a valid value.
  private static String[] allTimeoutsBut(String property) {
    return TIMEOUTS.stream().filter(timeout -> !timeout.equals(property)).map(timeout -> timeout + "=PT30M")
      .toArray(String[]::new);
  }

  static Stream<Arguments> eachVariable() {
    return Stream.of(Arguments.of(POSTING_TIMEOUT, "${EXCHANGE_POSTING_TIMEOUT:PT30M}"),
      Arguments.of(SCREENING_TIMEOUT, "${EXCHANGE_SCREENING_TIMEOUT:PT30M}"),
      Arguments.of(SWEEP_TIMEOUT, "${EXCHANGE_SWEEP_TIMEOUT:PT2H}"),
      Arguments.of(VENUE_CREDIT_TIMEOUT, "${EXCHANGE_VENUE_CREDIT_TIMEOUT:PT2H}"),
      Arguments.of(VENUE_ORDER_TIMEOUT, "${EXCHANGE_VENUE_ORDER_TIMEOUT:PT30M}"),
      Arguments.of(PAYOUT_TIMEOUT, "${EXCHANGE_PAYOUT_TIMEOUT:PT2H}"),
      Arguments.of(REFUND_TIMEOUT, "${EXCHANGE_REFUND_TIMEOUT:PT2H}"),
      Arguments.of(MAX_VENUE_ORDERS, "${EXCHANGE_MAX_VENUE_ORDERS:5}"));
  }
}
