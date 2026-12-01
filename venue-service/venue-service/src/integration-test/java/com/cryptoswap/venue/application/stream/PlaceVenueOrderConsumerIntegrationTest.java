package com.cryptoswap.venue.application.stream;

import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.aNewPlaceVenueOrderCommand;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.times;

import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.PlaceVenueOrderCommand;
import com.cryptoswap.venue.api.model.VenueTopics;
import com.cryptoswap.venue.domain.common.model.CryptoAmount;
import com.cryptoswap.venue.domain.exceptions.VenueOrderRaceException;
import com.cryptoswap.venue.domain.venueorder.VenueOrderService;
import com.cryptoswap.venue.domain.venueorder.model.events.PlaceVenueOrder;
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

// The placeVenueOrder binding (ADR-0014): a valid command reaches the domain once; a transient failure
// is tried five times in all, then dead-lettered; a command that breaks the contract is dead-lettered
// without reaching the domain.
class PlaceVenueOrderConsumerIntegrationTest extends FullContextIntegrationTest {

  private static final String COMMANDS = "test-" + VenueTopics.PLACE_ORDER_COMMANDS;
  private static final String DEAD_LETTERS = "test-" + VenueTopics.PLACE_ORDER_COMMANDS_DLQ;
  private static final Duration WAIT = Duration.ofSeconds(30);

  // The domain is replaced only here, to make it fail on demand; every other test runs it for real.
  @MockitoBean
  private VenueOrderService service;

  private final KafkaTestClient kafka;

  @Autowired
  PlaceVenueOrderConsumerIntegrationTest(ObjectMapper objectMapper, Environment environment) {
    super(objectMapper);
    this.kafka = new KafkaTestClient(
      Objects.requireNonNull(environment.getProperty("spring.cloud.stream.kafka.binder.brokers")), objectMapper);
  }

  private static PlaceVenueOrder requestOf(PlaceVenueOrderCommand command) {
    return new PlaceVenueOrder(command.exchangeId(), command.idempotencyReference(),
      new CryptoAmount(command.amount(), com.cryptoswap.venue.domain.common.model.Asset.ETH),
      com.cryptoswap.venue.domain.common.model.Asset.USDT);
  }

  @Test
  void shouldHandAValidCommandToTheDomain() {
    // given
    var command = aNewPlaceVenueOrderCommand(Asset.ETH, "0.5", Asset.USDT);

    // when
    kafka.send(COMMANDS, command.exchangeId().toString(), command);

    // then
    await().atMost(WAIT).untilAsserted(() -> then(service).should().handle(requestOf(command)));
  }

  @Test
  void shouldTryATransientFailureFiveTimesThenDeadLetterIt() {
    // given
    var command = aNewPlaceVenueOrderCommand(Asset.ETH, "0.5", Asset.USDT);
    willThrow(VenueOrderRaceException.inProgress(command.idempotencyReference()))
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
    var invalid = new PlaceVenueOrderCommand(exchangeId, "", Asset.ETH, BigDecimal.ZERO, Asset.USDT);

    // when
    kafka.send(COMMANDS, exchangeId.toString(), invalid);

    // then
    assertThat(deadLetterArrives(exchangeId)).isTrue();
    then(service).shouldHaveNoInteractions();
  }

  @Test
  void shouldDeadLetterACommandThatCannotBeARequestWithoutReachingTheDomain() {
    // given
    var command = aNewPlaceVenueOrderCommand(Asset.USDT, "10.1234567", Asset.BTC);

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
