package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.uniqueCooledExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingReference;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueNewExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.cooldownScreeningReference;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withScreeningCooldownDeposit;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.depositScreeningDecision;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningReference;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.DepositScreeningDecision;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeQueryHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.ExtraDepositWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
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

class DepositScreeningResultConsumerIntegrationTest extends FullContextIntegrationTest {

  private static final Duration PATIENCE = Duration.ofSeconds(20);

  @MockitoSpyBean
  private ExchangeWorkflowSignals signals;
  @MockitoSpyBean
  private ExtraDepositWorkflowSignals extraDepositSignals;
  @Autowired
  private ExchangeRepository exchanges;

  private final String kafkaBrokers;
  private final String topic;
  private final ExchangeCommandHandler commandHandler;
  private final ExchangeQueryHandler queryHandler;
  private final WorkflowClient workflowClient;
  private final MeterRegistry meterRegistry;

  private KafkaTestProducer producer;
  private KafkaTestTopic deadLetters;

  @Autowired
  DepositScreeningResultConsumerIntegrationTest(ObjectMapper objectMapper, Environment environment,
    EventRouting routing, ExchangeCommandHandler commandHandler, ExchangeQueryHandler queryHandler,
    WorkflowClient workflowClient, MeterRegistry meterRegistry) {
    super(objectMapper);
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.topic = routing.inbound().get("deposit-screening-result");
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
  void shouldHaveTheExchangesWorkflowApplyTheDecision() {
    // given
    var exchangeId = screeningWithRunningWorkflow();

    // when
    send(depositScreeningDecision(exchangeId, Decision.HOLD));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_HELD));
  }

  @Test
  void shouldHandACooldownDepositsDecisionToItsOwnWorkflow() {
    // given
    var exchange = exchanges.save(withScreeningCooldownDeposit(uniqueCooledExchange()));
    var reference = cooldownScreeningReference(exchange);

    // when
    send(new DepositScreeningDecision(exchange.publicId(), reference, Decision.PROCEED));

    // then
    then(extraDepositSignals).should(timeout(PATIENCE.toMillis())).screeningResult(exchange.publicId(),
      EXTRA_TRANSFER_ID, reference, ScreeningDecision.PROCEED);
    then(signals).should(never()).depositScreened(eq(exchange.publicId()), anyString(), any());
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
  void shouldDeadLetterAResultWithNoDecisionWithoutSignalling() {
    // given
    var exchangeId = UUID.randomUUID();
    var before = deadLettersCounted();

    // when
    send(depositScreeningDecision(exchangeId, null));

    // then
    assertThat(deadLetteredAndCounted(exchangeId.toString(), before)).hasSize(1);
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldDeadLetterAResultWhoseWorkflowNeverStartsOnceItsRetriesAreSpent() {
    // given
    var exchangeId = UUID.randomUUID();
    var before = deadLettersCounted();

    // when
    send(depositScreeningDecision(exchangeId, Decision.PROCEED));

    // then
    assertThat(deadLetteredAndCounted(exchangeId.toString(), before)).hasSize(1);
    then(signals).should(times(5)).depositScreened(exchangeId, screeningReference(exchangeId),
      ScreeningDecision.PROCEED);
  }

  private void send(DepositScreeningDecision result) {
    producer.send(topic, Objects.requireNonNull(result.exchangeId()).toString(),
      objectMapper.writeValueAsString(result));
  }

  private List<ConsumerRecord<String, String>> deadLetteredAndCounted(String key, double before) {
    var records = deadLetters.await(record -> key.equals(record.key()), 1, PATIENCE);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(deadLettersCounted()).isEqualTo(before + 1));
    return records;
  }

  private double deadLettersCounted() {
    return meterRegistry.counter(DeadLetterConsumer.METRIC, "queue", topic + EventRouting.DEAD_LETTER_SUFFIX)
      .count();
  }

  private UUID screeningWithRunningWorkflow() {
    var created = uniqueNewExchange();
    commandHandler.create(created);
    var exchangeId = created.exchangeId();
    await().atMost(PATIENCE).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .ignoreExceptionsInstanceOf(WorkflowNotFoundException.class)
      .until(() -> workflowClient.newUntypedWorkflowStub(exchangeId.toString()).describe()
        .getStatus() == WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    signals.depositSeen(exchangeId, seenDeposit(2));
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_POSTING_TRIGGERED));
    signals.depositPosted(exchangeId, postingReference(exchangeId), PostingOutcome.POSTED);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED));
    return exchangeId;
  }
}
