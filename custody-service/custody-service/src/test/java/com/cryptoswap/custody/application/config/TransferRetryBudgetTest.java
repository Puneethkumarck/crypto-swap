package com.cryptoswap.custody.application.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

// The production figures of application.yml, with each environment variable at its default. A
// delivery holds a transfer for the claim; the claim must outlast every BitGo call one delivery
// makes, and the requestTransfer binding's retries must span longer than the claim, so a
// redelivery after a delivery died holding it reaches BitGo's record instead of the dead-letter
// topic (ADR-0022).
class TransferRetryBudgetTest {

  // The look-up of an earlier send, the address check and the send.
  private static final int BITGO_CALLS_PER_DELIVERY = 3;
  private static final Duration MAX_POLL_INTERVAL = Duration.ofMinutes(5);
  private static final String CONSUMER = "spring.cloud.stream.bindings.requestTransfer-in-0.consumer.";

  private static Binder binder;

  @BeforeAll
  static void loadTheProductionConfiguration() throws IOException {
    var environment = new StandardEnvironment();
    new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml"))
      .forEach(source -> environment.getPropertySources().addLast(source));
    binder = Binder.get(environment);
  }

  @Test
  void shouldHoldTheClaimLongerThanEveryBitGoCallOfOneDelivery() {
    // given
    var oneCall = millis("spring.cloud.openfeign.client.config.bitgo.connect-timeout")
      .plus(millis("spring.cloud.openfeign.client.config.bitgo.read-timeout"));

    // when
    var claim = claim();

    // then
    assertThat(claim).isGreaterThan(oneCall.multipliedBy(BITGO_CALLS_PER_DELIVERY));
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
    var oneCall = millis("spring.cloud.openfeign.client.config.bitgo.connect-timeout")
      .plus(millis("spring.cloud.openfeign.client.config.bitgo.read-timeout"));
    var attempts = binder.bind(CONSUMER + "max-attempts", Integer.class).get();
    var recordsPerPoll = binder.bind(
      "spring.cloud.stream.kafka.bindings.requestTransfer-in-0.consumer.configuration.max.poll.records",
      Integer.class).get();

    // when
    var worstPoll = oneCall.multipliedBy((long) BITGO_CALLS_PER_DELIVERY * attempts).plus(waitsBetweenAttempts())
      .multipliedBy(recordsPerPoll);

    // then
    assertThat(worstPoll).isLessThan(MAX_POLL_INTERVAL);
  }

  private static Duration claim() {
    return binder.bind("application.transfer.claim", Duration.class).get();
  }

  // The binder's back-off: initial, times the multiplier after each attempt, capped at the maximum.
  private static Duration waitsBetweenAttempts() {
    var attempts = binder.bind(CONSUMER + "max-attempts", Integer.class).get();
    var wait = (double) binder.bind(CONSUMER + "back-off-initial-interval", Long.class).get();
    var multiplier = binder.bind(CONSUMER + "back-off-multiplier", Double.class).get();
    var max = binder.bind(CONSUMER + "back-off-max-interval", Long.class).get();
    var total = 0L;
    for (int attempt = 1; attempt < attempts; attempt++) {
      total += (long) Math.min(wait, max);
      wait *= multiplier;
    }
    return Duration.ofMillis(total);
  }

  private static Duration millis(String name) {
    return Duration.ofMillis(binder.bind(name, Long.class).get());
  }
}
