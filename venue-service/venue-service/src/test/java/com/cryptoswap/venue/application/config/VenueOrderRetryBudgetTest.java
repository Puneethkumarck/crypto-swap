package com.cryptoswap.venue.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;
import java.util.Objects;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.DurationStyle;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

// The production figures of application.yml, with each environment variable at its default. A
// delivery holds a Venue Order for the claim; the claim must outlast every Binance call one delivery
// makes, and the placeVenueOrder binding's retries must span longer than the claim, so a redelivery
// after a delivery died holding it reaches the look-up instead of the dead-letter topic (ADR-0022).
class VenueOrderRetryBudgetTest {

  // Between two claims a delivery reads the market's step and places the order, or looks the order
  // up and reads its trades; then, for an order that left something unfilled, it reads the market's
  // limits and its last price (#26).
  private static final int BINANCE_CALLS_PER_DELIVERY = 4;
  private static final Duration MAX_POLL_INTERVAL = Duration.ofMinutes(5);
  private static final String CONSUMER = "spring.cloud.stream.bindings.placeVenueOrder-in-0.consumer.";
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

  @Test
  void shouldRetryARequestForLongerThanTheClaim() {
    // when
    var retries = waitsBetweenAttempts();

    // then
    assertThat(retries).isGreaterThan(claim());
  }

  @Test
  void shouldKeepTheRetriesOfOneRecordWithinThePollInterval() {
    // given
    var attempts = value(CONSUMER + "max-attempts", Integer.class);
    var recordsPerPoll = value(
      "spring.cloud.stream.kafka.bindings.placeVenueOrder-in-0.consumer.configuration.max.poll.records",
      Integer.class);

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
    return DurationStyle.detectAndParse(value("application.venue-order.claim", String.class));
  }

  // The binder's back-off: initial, times the multiplier after each attempt, capped at the maximum.
  private static Duration waitsBetweenAttempts() {
    var attempts = value(CONSUMER + "max-attempts", Integer.class);
    var wait = (double) value(CONSUMER + "back-off-initial-interval", Long.class);
    var multiplier = value(CONSUMER + "back-off-multiplier", Double.class);
    var max = value(CONSUMER + "back-off-max-interval", Long.class);
    var total = 0L;
    for (int attempt = 1; attempt < attempts; attempt++) {
      total += (long) Math.min(wait, max);
      wait *= multiplier;
    }
    return Duration.ofMillis(total);
  }

  // The value, with each environment variable at its default.
  private static <T> T value(String name, Class<T> type) {
    return Objects.requireNonNull(environment.getProperty(name, type), name);
  }

  private static Duration millis(String name) {
    return Duration.ofMillis(value(name, Long.class));
  }
}
