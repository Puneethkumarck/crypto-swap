package com.cryptoswap.compliance.domain.screening;

import static com.cryptoswap.compliance.test.fixtures.DepositScreeningRecordFixtures.SOME_DEPOSIT_TRANSACTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.compliance.application.config.EventRouting;
import com.cryptoswap.compliance.domain.exceptions.DuplicateScreeningReferenceException;
import com.cryptoswap.compliance.domain.screening.model.core.ScreeningResult;
import com.cryptoswap.compliance.domain.screening.model.events.DepositScreeningRequestedEvent;
import com.cryptoswap.compliance.test.FullContextIntegrationTest;
import com.cryptoswap.compliance.test.KafkaTestTopic;
import com.cryptoswap.compliance.test.TestcontainersConfiguration;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

// The record and its result commit together: the outbox row of a write that fails is rolled back with it, so
// nothing is published for it.
class DepositScreeningCommandHandlerIntegrationTest extends FullContextIntegrationTest {

  private final DepositScreeningCommandHandler commandHandler;
  private final String kafkaBrokers;
  private final EventRouting routing;

  @Autowired
  DepositScreeningCommandHandlerIntegrationTest(ObjectMapper objectMapper,
    DepositScreeningCommandHandler commandHandler, Environment environment, EventRouting routing) {
    super(objectMapper);
    this.commandHandler = commandHandler;
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.routing = routing;
  }

  @Test
  void shouldPublishNothingForAWriteThatFails() {
    // given
    var exchangeId = UUID.randomUUID();
    var request = new DepositScreeningRequestedEvent(exchangeId, exchangeId + ":DEPOSIT_SCREENING",
      SOME_DEPOSIT_TRANSACTION);
    commandHandler.record(request, ScreeningResult.CLEAR);

    try (var results = new KafkaTestTopic(kafkaBrokers,
      routing.outputFor(DepositScreeningDecision.class).destination())) {

      // when
      var thrown = catchThrowable(() -> commandHandler.record(request, ScreeningResult.FLAGGED));

      // then
      assertThat(thrown).isInstanceOf(DuplicateScreeningReferenceException.class);
      results.await(record -> isFor(record, exchangeId), 1, Duration.ofSeconds(20));
      assertThat(results.readFor(record -> isFor(record, exchangeId), Duration.ofSeconds(2)))
        .extracting(record -> objectMapper.readValue(record.value(), DepositScreeningDecision.class).decision())
        .containsExactly(com.cryptoswap.compliance.api.model.Decision.PROCEED);
    }
  }

  private static boolean isFor(ConsumerRecord<String, String> record, UUID exchangeId) {
    return exchangeId.toString().equals(record.key());
  }
}
