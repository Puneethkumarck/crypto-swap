package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingReference;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueNewExchange;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.completedWithdrawal;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.ethAmount;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.failedWithdrawal;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutReference;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostingReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.venueCreditReference;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderPostingReference;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderReference;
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
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import com.cryptoswap.venue.api.model.WithdrawalOutcome;
import com.cryptoswap.venue.api.model.WithdrawalSettledEvent;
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

// Drives the withdrawalResult binding through a real broker and the Temporal dev server, playing venue-service on its
// withdrawal result topic (#28). Each test uses an Exchange of its own. The Workflow signals are spied on only to see a
// delivery attempted; they run for real.
class WithdrawalResultConsumerIntegrationTest extends FullContextIntegrationTest {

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
  WithdrawalResultConsumerIntegrationTest(ObjectMapper objectMapper, Environment environment, EventRouting routing,
    ExchangeCommandHandler commandHandler, ExchangeQueryHandler queryHandler, WorkflowClient workflowClient,
    MeterRegistry meterRegistry) {
    super(objectMapper);
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.topic = routing.inbound().get("withdrawal-result");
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

  // A completed payout moves the Exchange to Finished, and the Workflow goes on to request its Posting.
  @Test
  void shouldHaveTheExchangesWorkflowApplyACompletedPayout() {
    // given
    var exchangeId = payingOutWithRunningWorkflow();

    // when
    send(completedWithdrawal(exchangeId, "8.07470021", "0.0004"));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.PAYOUT_POSTING_TRIGGERED));
  }

  @Test
  void shouldHaveTheExchangesWorkflowApplyAFailedPayout() {
    // given
    var exchangeId = payingOutWithRunningWorkflow();

    // when
    send(failedWithdrawal(exchangeId, "8.07470021"));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.PAYOUT_FAILED));
  }

  @Test
  void shouldDropTheResultOfAClosedWorkflowWithoutDeadLetteringIt() {
    // given
    var exchangeId = payingOutWithRunningWorkflow();
    workflowClient.newUntypedWorkflowStub(exchangeId.toString()).terminate("closed for the test");
    var before = deadLettersCounted();

    // when
    send(completedWithdrawal(exchangeId, "8.07470021", "0.0004"));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> then(signals).should()
      .payoutSettled(exchangeId, payoutReference(exchangeId), COMPLETED_PAYOUT));
    assertThat(queryHandler.get(exchangeId).getCurrentState()).isEqualTo(Exchange.Stage.PAYOUT_TRIGGERED);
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
    UnaryOperator<WithdrawalSettledEvent> breaking) {
    // given
    var exchangeId = UUID.randomUUID();
    var before = deadLettersCounted();

    // when
    send(breaking.apply(completedWithdrawal(exchangeId, "8.07470021", "0.0004")));

    // then
    assertThat(deadLetteredAndCounted(exchangeId.toString(), before)).hasSize(1);
    then(signals).shouldHaveNoInteractions();
  }

  static Stream<Arguments> contractBreaks() {
    return Stream.of(
      breaking("no reference", result -> with(result, null, result.amount(), result.outcome(),
        result.transactionHash(), result.fee())),
      breaking("no outcome", result -> with(result, result.idempotencyReference(), result.amount(), null,
        result.transactionHash(), result.fee())),
      breaking("no amount", result -> with(result, result.idempotencyReference(), null, result.outcome(),
        result.transactionHash(), result.fee())),
      breaking("no transaction hash", result -> with(result, result.idempotencyReference(), result.amount(),
        result.outcome(), null, result.fee())),
      breaking("no fee", result -> with(result, result.idempotencyReference(), result.amount(), result.outcome(),
        result.transactionHash(), null)),
      breaking("a fee of the whole amount", result -> with(result, result.idempotencyReference(), result.amount(),
        result.outcome(), result.transactionHash(), ethAmount("8.07470021"))),
      breaking("a fee in another Asset", result -> with(result, result.idempotencyReference(), result.amount(),
        result.outcome(), result.transactionHash(), new CryptoAmountResponse("0.0001", Asset.BTC))),
      breaking("an amount of zero", result -> with(result, result.idempotencyReference(), ethAmount("0"),
        WithdrawalOutcome.FAILED, null, null)));
  }

  private static Arguments breaking(String broken, UnaryOperator<WithdrawalSettledEvent> breaking) {
    return Arguments.of(broken, breaking);
  }

  @SuppressWarnings("NullAway")
  private static WithdrawalSettledEvent with(WithdrawalSettledEvent result, String reference,
    CryptoAmountResponse amount, WithdrawalOutcome outcome, String transactionHash, CryptoAmountResponse fee) {
    return new WithdrawalSettledEvent(result.withdrawalId(), result.exchangeId(), reference, amount, result.address(),
      outcome, result.venueWithdrawalReference(), transactionHash, fee, result.failureReason(), result.settledAt());
  }

  private void send(WithdrawalSettledEvent result) {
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

  // An Exchange whose deposit is converted in one Venue Order and whose Workflow waits for its payout's result.
  private UUID payingOutWithRunningWorkflow() {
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
    signals.venueOrderSettled(exchangeId, venueOrderReference(exchangeId, 1), FILLED_ORDER);
    signals.depositPosted(exchangeId, venueOrderPostingReference(exchangeId, 1), PostingOutcome.POSTED);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).payout())
      .extracting(payout -> payout.reference()).isEqualTo(payoutReference(exchangeId)));
    clearInvocations(signals);
    return exchangeId;
  }
}
