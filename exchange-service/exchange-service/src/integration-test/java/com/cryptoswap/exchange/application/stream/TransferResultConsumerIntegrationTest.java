package com.cryptoswap.exchange.application.stream;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.completed;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.failed;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingReference;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.uniquePostedExchange;
import static com.cryptoswap.exchange.test.fixtures.EstimateFixtures.BTC_ETH_QUOTE;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueNewExchange;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.EXTRA_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.ExtraDepositFixtures.withConfirmingExtraDeposit;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.screeningReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;

import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.custody.api.model.TransferSettledEvent;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeQueryHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.ExchangeWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.ExtraDepositWorkflowSignals;
import com.cryptoswap.exchange.domain.exchange.model.core.Exchange;
import com.cryptoswap.exchange.domain.exchange.model.core.ExtraDeposit;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import com.cryptoswap.venue.api.model.Asset;
import com.cryptoswap.venue.api.model.FundingAddressResponse;
import io.grpc.StatusRuntimeException;
import io.micrometer.core.instrument.MeterRegistry;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowNotFoundException;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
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

class TransferResultConsumerIntegrationTest extends FullContextIntegrationTest {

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
  TransferResultConsumerIntegrationTest(ObjectMapper objectMapper, Environment environment, EventRouting routing,
    ExchangeCommandHandler commandHandler, ExchangeQueryHandler queryHandler, WorkflowClient workflowClient,
    MeterRegistry meterRegistry) {
    super(objectMapper);
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.topic = routing.inbound().get("transfer-result");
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
  void shouldHaveTheExchangesWorkflowApplyACompletedSweep() {
    // given
    var exchangeId = sweepingWithRunningWorkflow();

    // when
    send(exchangeId.toString(), completed(sweepOf(exchangeId), SOME_SWEEP_HASH, new BigDecimal("0.0001"),
      AssetCode.BTC));

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.VENUE_CREDIT_TRIGGERED));
  }

  @Test
  void shouldSkipAResultOfNoExchangeThatIsNotADepositReturnWithoutDeadLetteringIt() {
    // given
    var key = UUID.randomUUID().toString();
    var refund = new RequestTransferCommand("refund-" + key, TransferPurpose.REFUND_FROM_HOLDING, null,
      AssetCode.BTC, new BigDecimal("0.01"), SOME_FUNDING_ADDRESS, null, null);
    send(key, failed(refund, "400 InsufficientBalance"));
    var before = deadLettersCounted();

    // when
    producer.send(topic, key, "not json");

    // then
    assertThat(deadLetteredAndCounted(key, before)).singleElement()
      .extracting(record -> record.value()).isEqualTo("not json");
    then(signals).shouldHaveNoInteractions();
  }

  @Test
  void shouldHandAnExtraDepositsReturnToItsOwnWorkflow() {
    // given
    var exchange = exchanges.save(withConfirmingExtraDeposit(uniquePostedExchange()));
    var reference = exchange.publicId() + ":X" + ExtraDeposit.referenceHashOf(EXTRA_TRANSFER_ID) + ":RETURN:1";
    var request = new RequestTransferCommand(reference, TransferPurpose.RETURN_DEPOSIT, exchange.publicId(),
      AssetCode.ETH, new BigDecimal("1.249"), "0x52908400098527886E0F7030069857D2E4169EE7", EXTRA_TRANSFER_ID,
      exchange.depositAddress());

    // when
    send(exchange.publicId().toString(), completed(request, "0xreturn", new BigDecimal("0.0004"), AssetCode.ETH));

    // then
    then(extraDepositSignals).should(timeout(PATIENCE.toMillis())).transferResult(eq(exchange.publicId()),
      eq(EXTRA_TRANSFER_ID), eq(reference), any());
    then(signals).should(never()).transferSettled(eq(exchange.publicId()), anyString(), any());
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
  void shouldDeadLetterACompletedResultWithoutAHashWithoutSignalling() {
    // given
    var exchangeId = UUID.randomUUID();
    var before = deadLettersCounted();

    // when
    send(exchangeId.toString(), completed(sweepOf(exchangeId), null, null, null));

    // then
    assertThat(deadLetteredAndCounted(exchangeId.toString(), before)).hasSize(1);
    then(signals).shouldHaveNoInteractions();
  }

  private void send(String key, TransferSettledEvent result) {
    producer.send(topic, key, objectMapper.writeValueAsString(result));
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

  private static RequestTransferCommand sweepOf(UUID exchangeId) {
    return sweepRequest(exchangeId, AssetCode.BTC, "0.5", SOME_FUNDING_ADDRESS);
  }

  private UUID sweepingWithRunningWorkflow() {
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
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_POSTING_TRIGGERED));
    signals.depositPosted(exchangeId, postingReference(exchangeId), PostingOutcome.POSTED);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.DEPOSIT_SCREENING_TRIGGERED));
    signals.depositScreened(exchangeId, screeningReference(exchangeId), ScreeningDecision.PROCEED);
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(queryHandler.get(exchangeId).getCurrentState())
      .isEqualTo(Exchange.Stage.SWEEP_TRIGGERED));
    return exchangeId;
  }
}
