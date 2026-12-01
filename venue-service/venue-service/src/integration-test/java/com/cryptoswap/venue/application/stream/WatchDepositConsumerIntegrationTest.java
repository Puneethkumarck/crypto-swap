package com.cryptoswap.venue.application.stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.VenueTopics;
import com.cryptoswap.venue.api.model.WatchDepositCommand;
import com.cryptoswap.venue.domain.depositwatch.DepositWatchCommandHandler;
import com.cryptoswap.venue.domain.exceptions.DepositWatchRaceException;
import com.cryptoswap.venue.test.FullContextIntegrationTest;
import com.cryptoswap.venue.test.utility.KafkaTestClient;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// The watchDeposit binding's retries and dead letters (ADR-0014): a transient failure is tried three
// times in all, then dead-lettered; an invalid command is dead-lettered without reaching the domain.
class WatchDepositConsumerIntegrationTest extends FullContextIntegrationTest {

  private static final String COMMANDS = "test-" + VenueTopics.WATCH_DEPOSIT_COMMANDS;
  private static final String DEAD_LETTERS = "test-" + VenueTopics.WATCH_DEPOSIT_COMMANDS_DLQ;
  private static final Duration WAIT = Duration.ofSeconds(30);

  @MockitoBean
  private DepositWatchCommandHandler handler;

  private final KafkaTestClient kafka;

  @Autowired
  WatchDepositConsumerIntegrationTest(ObjectMapper objectMapper, Environment environment) {
    super(objectMapper);
    this.kafka = new KafkaTestClient(
      Objects.requireNonNull(environment.getProperty("spring.cloud.stream.kafka.binder.brokers")), objectMapper);
  }

  @Test
  void shouldTryATransientFailureThreeTimesThenDeadLetterIt() {
    // given
    var command = command();
    doThrow(DepositWatchRaceException.referenceTaken(command.idempotencyReference(), new IllegalStateException()))
      .when(handler).handle(any());

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    assertThat(deadLetterArrives(command.exchangeId())).isTrue();
    verify(handler, timeout(1000).times(3)).handle(any());
  }

  @Test
  void shouldDeadLetterAnInvalidCommandWithoutReachingTheDomain() {
    // given
    var exchangeId = UUID.randomUUID();
    var invalid = new WatchDepositCommand(exchangeId, "", Asset.BTC, "abc");

    // when
    kafka.send(COMMANDS, exchangeId.toString(), invalid);

    // then
    assertThat(deadLetterArrives(exchangeId)).isTrue();
    verify(handler, never()).handle(any());
  }

  private boolean deadLetterArrives(UUID exchangeId) {
    var key = exchangeId.toString();
    return kafka.recordsUntil(DEAD_LETTERS, WAIT, found -> found.stream().anyMatch(r -> key.equals(r.key())))
      .stream().anyMatch(record -> key.equals(record.key()));
  }

  private static WatchDepositCommand command() {
    var exchangeId = UUID.randomUUID();
    return new WatchDepositCommand(exchangeId, "sweep-" + exchangeId, Asset.ETH, "0x" + "ab".repeat(32));
  }
}
