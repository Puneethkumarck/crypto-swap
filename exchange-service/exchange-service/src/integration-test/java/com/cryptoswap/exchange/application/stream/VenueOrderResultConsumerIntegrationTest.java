package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingReference;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueNewExchange;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostingReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.venueCreditReference;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.partFilledOrderResult;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderReference;
import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.amountOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.clearInvocations;

import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeQueryHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import com.cryptoswap.venue.api.model.VenueOrderContractFixtures.VenueOrderSettledEventBuilder;
import com.cryptoswap.venue.api.model.VenueOrderSettledEvent;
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
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

// Drives the venueOrderResult binding through a real broker and the Temporal dev server, playing venue-service on its
// result topic (#26). Each test uses an Exchange of its own. The Workflow signals are spied on only to see a delivery
// attempted; they run for real.
class VenueOrderResultConsumerIntegrationTest extends FullContextIntegrationTest {

  private static final Duration PATIENCE = Duration.ofSeconds(20);

  @MockitoSpyBean
  private ExchangeWorkflowSignals signals;

  private final String kafkaBrokers;
  private final String topic;
  private final ExchangeCommandHandler commandHandler;
  private final ExchangeQueryHandler queryHandler;
  private final WorkflowClient workflowClient;
  private final MeterRegistry meterRegistry;

  private KafkaTestProducer producer;
  private KafkaTestTopic deadLetters;

  @Autowired
  VenueOrderResultConsumerIntegrationTest(ObjectMapper objectMapper, Environment environment, EventRouting routing,
    ExchangeCommandHandler commandHandler, ExchangeQueryHandler queryHandler, WorkflowClient workflowClient,
    MeterRegistry meterRegistry) {
    super(objectMapper);
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.topic = routing.inbound().get("venue-order-result");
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
  void shouldHaveTheExchangesWorkflowApplyTheResult() {
    // given
    var exchangeId = orderingWithRunningWorkflow();

    // when
    send(partFilledOrderResult(exchangeId).build());

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.VENUE_ORDER_POSTING_TRIGGERED));
  }

  @Test
  void shouldDropTheResultOfAClosedWorkflowWithoutDeadLetteringIt() {
    // given
    var exchangeId = orderingWithRunningWorkflow();
    workflowClient.newUntypedWorkflowStub(exchangeId.toString()).terminate("closed for the test");
    var before = deadLettersCounted();

    // when
    send(partFilledOrderResult(exchangeId).build());

    // then
    await().atMost(PATIENCE).untilAsserted(() -> then(signals).should()
      .venueOrderSettled(exchangeId, venueOrderReference(exchangeId, 1), PART_FILLED_ORDER));
    assertThat(queryHandler.get(exchangeId).getCurrentState()).isEqualTo(Exchange.Stage.VENUE_ORDER_TRIGGERED);
    assertThat(deadLettersCounted()).isEqualTo(before);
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

  @ParameterizedTest(name = "{0}")
  @MethodSource("contractBreaks")
  void shouldDeadLetterAResultThatBreaksTheContractWithoutSignalling(String broken,
    UnaryOperator<VenueOrderSettledEventBuilder> breaking) {
    // given
    var exchangeId = UUID.randomUUID();
    var before = deadLettersCounted();

    // when
    send(breaking.apply(partFilledOrderResult(exchangeId)).build());

    // then
    assertThat(deadLetteredAndCounted(exchangeId.toString(), before)).hasSize(1);
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldDeadLetterAResultWithNoExchangeIdWithoutSignalling() {
    // given
    var key = UUID.randomUUID();
    var result = partFilledOrderResult(key).exchangeId(null).build();
    var before = deadLettersCounted();

    // when
    producer.send(topic, key.toString(), objectMapper.writeValueAsString(result));

    // then
    assertThat(deadLetteredAndCounted(key.toString(), before)).hasSize(1);
    then(signals).shouldHaveNoInteractions();
  }

  static Stream<Arguments> contractBreaks() {
    return Stream.of(
      breaking("no reference", result -> result.idempotencyReference(null)),
      breaking("no outcome", result -> result.outcome(null)),
      breaking("no amount sold", result -> result.sold(null)),
      breaking("no remainder", result -> result.unfilled(null)),
      breaking("no tradable remainder", result -> result.tradableRemainder(null)),
      breaking("no proceeds", result -> result.proceeds(null)),
      breaking("no Venue fee", result -> result.venueFee(null)),
      breaking("a negative figure", result -> result.sold(amountOf("-0.3", Asset.BTC))),
      breaking("a figure in the wrong Asset", result -> result.venueFee(amountOf("0.0048", Asset.BTC))),
      breaking("more tradable than unfilled", result -> result.tradableRemainder(amountOf("0.21", Asset.BTC))));
  }

  private static Arguments breaking(String broken, UnaryOperator<VenueOrderSettledEventBuilder> breaking) {
    return Arguments.of(broken, breaking);
  }

  private void send(VenueOrderSettledEvent result) {
    producer.send(topic, result.exchangeId().toString(), objectMapper.writeValueAsString(result));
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

  // An Exchange whose swept amount is recorded in the Ledger and whose Workflow waits for its first Venue Order's
  // result.
  private UUID orderingWithRunningWorkflow() {
    // The pair's limits, read again before the sweep (#30), admit the 0.5 BTC deposit.
    venueService.stubQuote(BTC_ETH_QUOTE);
    venueService.stubFundingAddress(new FundingAddressResponse(Asset.BTC, SOME_FUNDING_ADDRESS));
    var created = uniqueNewExchange();
    commandHandler.create(created);
    var exchangeId = created.exchangeId();
    await().atMost(PATIENCE).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .ignoreExceptionsInstanceOf(WorkflowNotFoundException.class)
      .until(() -> workflowClient.newUntypedWorkflowStub(exchangeId.toString()).describe()
        .getStatus() == WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);
    signals.depositSeen(exchangeId, seenDeposit(2));
    signals.depositPosted(exchangeId, postingReference(exchangeId), PostingOutcome.POSTED);
    signals.depositScreened(exchangeId, screeningReference(exchangeId), ScreeningDecision.PROCEED);
    signals.transferSettled(exchangeId, sweepReference(exchangeId), COMPLETED_SWEEP);
    signals.venueCredited(exchangeId, venueCreditReference(exchangeId));
    signals.depositPosted(exchangeId, sweepPostingReference(exchangeId), PostingOutcome.POSTED);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.VENUE_ORDER_TRIGGERED));
    clearInvocations(signals);
    return exchangeId;
  }
}
