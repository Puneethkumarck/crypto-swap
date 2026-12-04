package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.REQUIRED_CONFIRMATIONS;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositNotification;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_DEPOSIT_WINDOW;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueNewExchange;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.times;

import com.cryptoswap.custody.api.model.DepositNotification;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeQueryHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.model.core.Deposit;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.infrastructure.workflow.ExchangeWorkflowStart;
import com.cryptoswap.exchange.infrastructure.workflow.TemporalWorkflowStarter;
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
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

// Drives the depositNotification binding through a real broker and the Temporal dev server, playing custody-service
// on the deposit notification topic. Each test uses an Exchange of its own. The Workflow signals are spied on only
// to see a delivery attempted; they run for real.
class DepositNotificationConsumerIntegrationTest extends FullContextIntegrationTest {

  private static final Duration PATIENCE = Duration.ofSeconds(20);
  // Longer than a record's attempts in the test profile (0.5, 1, 2 and 4 s apart), so a record still being retried
  // is not taken for one left alone.
  private static final Duration QUIET = Duration.ofSeconds(9);

  @MockitoSpyBean
  private ExchangeWorkflowSignals signals;

  private final String kafkaBrokers;
  private final String topic;
  private final ExchangeCommandHandler commandHandler;
  private final ExchangeQueryHandler queryHandler;
  private final ExchangeRepository exchanges;
  private final TemporalWorkflowStarter workflowStarter;
  private final WorkflowClient workflowClient;
  private final MeterRegistry meterRegistry;
  private final Clock clock;

  private KafkaTestProducer producer;
  private KafkaTestTopic deadLetters;

  @Autowired
  DepositNotificationConsumerIntegrationTest(ObjectMapper objectMapper, Environment environment, EventRouting routing,
    ExchangeCommandHandler commandHandler, ExchangeQueryHandler queryHandler, ExchangeRepository exchanges,
    TemporalWorkflowStarter workflowStarter, WorkflowClient workflowClient, MeterRegistry meterRegistry,
    Clock clock) {
    super(objectMapper);
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.topic = routing.inbound().get("deposit-notification");
    this.commandHandler = commandHandler;
    this.queryHandler = queryHandler;
    this.exchanges = exchanges;
    this.workflowStarter = workflowStarter;
    this.workflowClient = workflowClient;
    this.meterRegistry = meterRegistry;
    this.clock = clock;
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
  void shouldHaveTheExchangesWorkflowRecordTheDeposit() {
    // given
    var exchangeId = createdWithRunningWorkflow();

    // when
    send(depositNotification(exchangeId, 0));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).deposit())
      .isEqualTo(Deposit.firstSeen(seenDeposit(0), REQUIRED_CONFIRMATIONS)));
  }

  @Test
  void shouldApplyANotificationThatArrivedBeforeItsWorkflowStarted() {
    // given
    // An Exchange whose record committed but whose Workflow the relay has not started yet.
    var exchange = Exchange.createNew(uniqueNewExchange(), SOME_DEPOSIT_WINDOW, clock).exchange();
    exchanges.save(exchange);
    send(depositNotification(exchange.publicId(), 0));
    await().atMost(PATIENCE).untilAsserted(
      () -> then(signals).should(atLeastOnce()).depositSeen(exchange.publicId(), seenDeposit(0)));

    // when
    workflowStarter.start(new ExchangeWorkflowStart(exchange.publicId(), exchange.depositDeadline()));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchange.publicId()).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_CONFIRMING));
  }

  @Test
  void shouldSkipADepositNoExchangeHoldsWithoutADeadLetter() {
    // given
    var notification = depositNotification(null, 0);

    // when
    send(notification);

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
    assertThat(deadLetteredAndCounted(key, before)).hasSize(1);
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldDeadLetterANotificationWithNoTransactionHashWithoutSignalling() {
    // given
    var exchangeId = UUID.randomUUID();
    var body = objectMapper.writeValueAsString(depositNotification(exchangeId, 0))
      .replaceFirst("\"transactionHash\":\"[0-9a-f]+\"", "\"transactionHash\":null");
    var before = deadLettersCounted();

    // when
    producer.send(topic, exchangeId.toString(), body);

    // then
    assertThat(deadLetteredAndCounted(exchangeId.toString(), before)).hasSize(1);
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldDeadLetterANotificationOfNothingReceivedWithoutSignalling() {
    // given
    var exchangeId = UUID.randomUUID();
    var body = objectMapper.writeValueAsString(depositNotification(exchangeId, 0))
      .replaceFirst("\"amount\":0\\.5", "\"amount\":0");
    var before = deadLettersCounted();

    // when
    producer.send(topic, exchangeId.toString(), body);

    // then
    assertThat(deadLetteredAndCounted(exchangeId.toString(), before)).hasSize(1);
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldDeadLetterANotificationWhoseWorkflowNeverStartsOnceItsRetriesAreSpent() {
    // given
    var exchangeId = UUID.randomUUID();
    var before = deadLettersCounted();

    // when
    send(depositNotification(exchangeId, 0));

    // then
    assertThat(deadLetteredAndCounted(exchangeId.toString(), before)).hasSize(1);
    then(signals).should(times(5)).depositSeen(exchangeId, seenDeposit(0));
  }

  private void send(DepositNotification notification) {
    var key = notification.exchangeId() == null
      ? notification.depositAddress()
      : notification.exchangeId().toString();
    producer.send(topic, key, objectMapper.writeValueAsString(notification));
  }

  // The records under the key once they are on the dead-letter topic and the dead-letter consumer has counted them, so
  // no test's count lands after the next test has read the counter.
  private List<ConsumerRecord<String, String>> deadLetteredAndCounted(String key, double before) {
    var records = deadLetters.await(record -> key.equals(record.key()), 1, PATIENCE);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted()).isEqualTo(before + 1));
    return records;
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
