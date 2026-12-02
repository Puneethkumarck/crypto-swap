package com.cryptoswap.venue.application.stream;

import static com.cryptoswap.venue.api.model.WithdrawalContractFixtures.aNewWithdrawCommand;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.times;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.VenueTopics;
import com.cryptoswap.venue.api.model.WithdrawCommand;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.WithdrawalRaceException;
import com.cryptoswap.venue.domain.withdrawal.WithdrawalService;
import com.cryptoswap.venue.domain.withdrawal.model.events.RequestWithdrawal;
import com.cryptoswap.venue.test.FullContextIntegrationTest;
import com.cryptoswap.venue.test.utility.KafkaTestClient;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

// The withdraw binding (ADR-0014): a valid command reaches the domain once; a transient failure is
// tried five times in all, then dead-lettered; a command that breaks the contract is dead-lettered
// without reaching the domain.
class WithdrawConsumerIntegrationTest extends FullContextIntegrationTest {

  private static final String COMMANDS = "test-" + VenueTopics.WITHDRAW_COMMANDS;
  private static final String DEAD_LETTERS = "test-" + VenueTopics.WITHDRAW_COMMANDS_DLQ;
  private static final Duration WAIT = Duration.ofSeconds(30);

  // The domain is replaced only here, to make it fail on demand; every other test runs it for real.
  @MockitoBean
  private WithdrawalService service;

  private final KafkaTestClient kafka;

  @Autowired
  WithdrawConsumerIntegrationTest(ObjectMapper objectMapper, Environment environment) {
    super(objectMapper);
    this.kafka = new KafkaTestClient(
      Objects.requireNonNull(environment.getProperty("spring.cloud.stream.kafka.binder.brokers")), objectMapper);
  }

  private static RequestWithdrawal requestOf(WithdrawCommand command) {
    return new RequestWithdrawal(command.exchangeId(), command.idempotencyReference(),
      new CryptoAmount(command.amount(), com.cryptoswap.venue.domain.common.model.Asset.ETH), command.address());
  }

  @Test
  void shouldHandAValidCommandToTheDomain() {
    // given
    var command = aNewWithdrawCommand(Asset.ETH, "0.5");

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    await().atMost(WAIT).untilAsserted(() -> then(service).should().handle(requestOf(command)));
  }

  @Test
  void shouldTryATransientFailureFiveTimesThenDeadLetterIt() {
    // given
    var command = aNewWithdrawCommand(Asset.ETH, "0.5");
    willThrow(WithdrawalRaceException.inProgress(command.idempotencyReference()))
      .given(service).handle(requestOf(command));

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    assertThat(deadLetterArrives(command.exchangeId())).isTrue();
    then(service).should(times(5)).handle(requestOf(command));
  }

  @Test
  void shouldDeadLetterAnInvalidCommandWithoutReachingTheDomain() {
    // given
    var exchangeId = UUID.randomUUID();
    var invalid = new WithdrawCommand(exchangeId, "withdrawal-" + exchangeId, Asset.ETH, new BigDecimal("0.5"),
      "0x5290 8400");

    // when
    kafka.send(COMMANDS, exchangeId.toString(), invalid);

    // then
    assertThat(deadLetterArrives(exchangeId)).isTrue();
    then(service).shouldHaveNoInteractions();
  }

  @Test
  void shouldDeadLetterACommandThatCannotBeARequestWithoutReachingTheDomain() {
    // given
    var command = aNewWithdrawCommand(Asset.USDT, "10.1234567");

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    assertThat(deadLetterArrives(command.exchangeId())).isTrue();
    then(service).shouldHaveNoInteractions();
  }

  private boolean deadLetterArrives(UUID exchangeId) {
    var key = exchangeId.toString();
    return kafka.recordsUntil(DEAD_LETTERS, WAIT, found -> found.stream().anyMatch(r -> key.equals(r.key())))
      .stream().anyMatch(record -> key.equals(record.key()));
  }
}
