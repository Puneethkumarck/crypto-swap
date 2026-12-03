package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositDroppedNotification;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositNotification;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueNewExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeQueryHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import io.grpc.StatusRuntimeException;
import io.micrometer.core.instrument.MeterRegistry;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

// Drives the depositDropped binding through a real broker and the Temporal dev server, playing custody-service on
// the deposit notification and deposit-dropped topics (#76). Each test uses an Exchange of its own. The Workflow
// signals are spied on only to see a delivery attempted; they run for real.
class DepositDroppedConsumerIntegrationTest extends FullContextIntegrationTest {

  private static final Duration PATIENCE = Duration.ofSeconds(20);
  // Longer than a record's attempts in the test profile (0.5, 1, 2 and 4 s apart), so a record still being retried
  // is not taken for one left alone.
  private static final Duration QUIET = Duration.ofSeconds(9);

  @MockitoSpyBean
  private ExchangeWorkflowSignals signals;

  private final String kafkaBrokers;
  private final String topic;
  private final String depositTopic;
  private final ExchangeCommandHandler commandHandler;
  private final ExchangeQueryHandler queryHandler;
  private final WorkflowClient workflowClient;
  private final MeterRegistry meterRegistry;

  private KafkaTestProducer producer;
  private KafkaTestTopic deadLetters;

  @Autowired
  DepositDroppedConsumerIntegrationTest(ObjectMapper objectMapper, Environment environment, EventRouting routing,
    ExchangeCommandHandler commandHandler, ExchangeQueryHandler queryHandler, WorkflowClient workflowClient,
    MeterRegistry meterRegistry) {
    super(objectMapper);
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.topic = routing.inbound().get("deposit-dropped-notification");
    this.depositTopic = routing.inbound().get("deposit-notification");
    this.commandHandler = commandHandler;
    this.queryHandler = queryHandler;
    this.workflowClient = workflowClient;
    this.meterRegistry = meterRegistry;
  }

  @BeforeEach
  void openTopics() {
    producer = new KafkaTestProducer(kafkaBrokers);
    deadLetters = new KafkaTestTopic(kafkaBrokers, topic + EventRouting.DEAD_LETTER_SUFFIX);
  }

  @AfterEach
  void closeTopics() {
    deadLetters.close();
    producer.close();
  }

  @Test
  void shouldHaveTheExchangesWorkflowReturnItToWaiting() {
    // given
    var exchangeId = createdWithRunningWorkflow();
    producer.send(depositTopic, exchangeId.toString(),
      objectMapper.writeValueAsString(depositNotification(exchangeId, 0)));
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_CONFIRMING));

    // when
    send(depositDroppedNotification(exchangeId));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.AWAITING_DEPOSIT));
    assertThat(queryHandler.get(exchangeId).deposit()).isNull();
  }

  @Test
  void shouldSkipADropNoExchangeHoldsWithoutADeadLetter() {
    // when
    send(depositDroppedNotification(null));

    // then
    assertThat(deadLetters.readFor(record -> SOME_DEPOSIT_ADDRESS.equals(record.key()), QUIET)).isEmpty();
  }

  @Test
  void shouldDeadLetterARecordThatIsNotJsonAtOnceAndCountIt() {
    // given
    var key = UUID.randomUUID().toString();
    var before = deadLettersCounted();

    // when
    producer.send(topic, key, "not json");

    // then
    assertThat(deadLetters.await(record -> key.equals(record.key()), 1, PATIENCE)).hasSize(1);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted()).isEqualTo(before + 1));
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldDeadLetterADropWithNoTransferIdWithoutSignalling() {
    // given
    var exchangeId = UUID.randomUUID();
    var body = objectMapper.writeValueAsString(depositDroppedNotification(exchangeId))
      .replaceFirst("\"transferId\":\"[0-9a-f]+\"", "\"transferId\":null");

    // when
    producer.send(topic, exchangeId.toString(), body);

    // then
    assertThat(deadLetters.await(record -> exchangeId.toString().equals(record.key()), 1, PATIENCE)).hasSize(1);
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldDeadLetterADropWhoseWorkflowNeverStartsOnceItsRetriesAreSpent() {
    // given
    var exchangeId = UUID.randomUUID();

    // when
    send(depositDroppedNotification(exchangeId));

    // then
    assertThat(deadLetters.await(record -> exchangeId.toString().equals(record.key()), 1, PATIENCE)).hasSize(1);
    then(signals).should(times(5)).depositDropped(exchangeId, SOME_TRANSFER_ID);
  }

  private void send(DepositDroppedNotification notification) {
    var key = notification.exchangeId() == null
      ? notification.depositAddress()
      : notification.exchangeId().toString();
    producer.send(topic, key, objectMapper.writeValueAsString(notification));
  }

  private double deadLettersCounted() {
    return meterRegistry.counter(DeadLetterConsumer.METRIC, "queue", topic + EventRouting.DEAD_LETTER_SUFFIX)
      .count();
  }

  private UUID createdWithRunningWorkflow() {
    var created = uniqueNewExchange();
    commandHandler.create(created);
    await().atMost(PATIENCE).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .ignoreExceptionsInstanceOf(WorkflowNotFoundException.class)
      .until(() -> workflowClient.newUntypedWorkflowStub(created.exchangeId().toString()).describe()
        .getStatus() == WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    return created.exchangeId();
  }
}
