package com.cryptoswap.venue.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

// The production figures of application.yml, with each environment variable at its default. A
// delivery holds a withdrawal for the claim, and keeps it after a send whose outcome is unknown; the
// claim must outlast every Binance call one delivery makes, and the withdraw binding's last wait must
// be longer than the claim, so a redelivery after any attempt's unknown send reaches the history
// look-up instead of the dead-letter topic (ADR-0022).
class WithdrawalRetryBudgetTest {

  // Between two claims a delivery looks the withdrawal up in the history and sends it.
  private static final int BINANCE_CALLS_PER_DELIVERY = 2;
  private static final Duration MAX_POLL_INTERVAL = Duration.ofMinutes(5);
  private static final String CONSUMER = "spring.cloud.stream.bindings.withdraw-in-0.consumer.";
  private static final String BINANCE = "spring.cloud.openfeign.client.config.binance.";

  private static StandardEnvironment environment;

  @BeforeAll
  static void loadTheProductionConfiguration() throws IOException {
    environment = new StandardEnvironment();
    new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"))
      .forEach(source -> environment.getPropertySources().addLast(source));
  }

  @Test
  void shouldHoldTheClaimLongerThanEveryBinanceCallOfOneDelivery() {
    // when
    var claim = claim();

    // then
    assertThat(claim).isGreaterThan(oneCall().multipliedBy(BINANCE_CALLS_PER_DELIVERY));
  }

  // A send whose outcome is unknown restarts the claim just before it, on any attempt but the last.
  // The fewest waits left after it is the last one alone, so that wait must outlast the claim for the
  // attempt after it to reach the look-up; the whole span then does too.
  @Test
  void shouldWaitLongerThanTheClaimBeforeTheLastAttempt() {
    // when
    var lastWait = waits().getLast();

    // then
    assertThat(lastWait).isGreaterThan(claim());
  }

  @Test
  void shouldKeepTheRetriesOfOneRecordWithinThePollInterval() {
    // given
    var attempts = value(CONSUMER + "max-attempts", Integer.class);
    var recordsPerPoll = value(
      "spring.cloud.stream.kafka.bindings.withdraw-in-0.consumer.configuration.max.poll.records", Integer.class);

    // when
    var worstPoll = oneCall().multipliedBy((long) BINANCE_CALLS_PER_DELIVERY * attempts).plus(waitsBetweenAttempts())
      .multipliedBy(recordsPerPoll);

    // then
    assertThat(worstPoll).isLessThan(MAX_POLL_INTERVAL);
  }

  private static Duration oneCall() {
    return millis(BINANCE + "connect-timeout").plus(millis(BINANCE + "read-timeout"));
  }

  private static Duration claim() {
    return DurationStyle.detectAndParse(value("application.withdrawal.claim", String.class));
  }

  private static Duration waitsBetweenAttempts() {
    return waits().stream().reduce(Duration.ZERO, Duration::plus);
  }

  // The binder's back-off: initial, times the multiplier after each attempt, capped at the maximum.
  private static List<Duration> waits() {
    var attempts = value(CONSUMER + "max-attempts", Integer.class);
    var wait = (double) value(CONSUMER + "back-off-initial-interval", Long.class);
    var multiplier = value(CONSUMER + "back-off-multiplier", Double.class);
    var max = value(CONSUMER + "back-off-max-interval", Long.class);
    var waits = new ArrayList<Duration>();
    for (int attempt = 1; attempt < attempts; attempt++) {
      waits.add(Duration.ofMillis((long) Math.min(wait, max)));
      wait *= multiplier;
    }
    return waits;
  }

  // The value, with each environment variable at its default.
  private static <T> T value(String name, Class<T> type) {
    return Objects.requireNonNull(environment.getProperty(name, type), name);
  }

  private static Duration millis(String name) {
    return Duration.ofMillis(value(name, Long.class));
  }
}
