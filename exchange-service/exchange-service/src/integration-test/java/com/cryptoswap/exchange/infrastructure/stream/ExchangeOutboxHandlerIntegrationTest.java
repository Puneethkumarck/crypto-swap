package com.cryptoswap.exchange.infrastructure.stream;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.releaseDepositAddressCommand;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.test.TestUtils.argThatIsEqualIgnoringTimestamps;
import static com.cryptoswap.exchange.test.fixtures.CooldownFixtures.uniqueCooledExchange;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.seenDeposit;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.depositReceivedPosting;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS_KEY;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueNewExchange;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.uniqueNewExchangeWithoutRefundAddress;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.COMPLETED_PAYOUT;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPosting;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostingReference;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.withdrawCommand;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.COMPLETED_REFUND;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_FEE_ESTIMATE;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_REASON;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPosting;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundPostingReference;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.refundRequest;
import static com.cryptoswap.exchange.test.fixtures.ScreeningFixtures.depositScreeningRequest;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.COMPLETED_SWEEP;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_SWEEP_HASH;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepRequest;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.watchRequest;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.PART_FILLED_ORDER;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.placeOrderCommand;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderPosting;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderPostingReference;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.atLeast;

import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.ReleaseDepositAddressCommand;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.exchange.api.model.ExchangeStatusChangedEvent;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.domain.exchange.ExchangeCommandHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeQueryHandler;
import com.cryptoswap.exchange.domain.exchange.ExchangeRepository;
import com.cryptoswap.exchange.domain.exchange.model.core.NewExchange;
import com.cryptoswap.exchange.domain.exchange.model.core.PostingOutcome;
import com.cryptoswap.exchange.domain.exchange.model.core.ScreeningDecision;
import com.cryptoswap.exchange.infrastructure.workflow.ExchangeWorkflowStart;
import com.cryptoswap.exchange.infrastructure.workflow.TemporalWorkflowStarter;
import com.cryptoswap.exchange.test.FullContextIntegrationTest;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.exchange.test.TestcontainersConfiguration;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.venue.api.model.PlaceVenueOrderCommand;
import com.cryptoswap.venue.api.model.WatchDepositCommand;
import com.cryptoswap.venue.api.model.WithdrawCommand;
import io.grpc.StatusRuntimeException;
import io.namastack.outbox.retry.OutboxRetryPolicy;
import io.temporal.api.common.v1.WorkflowExecution;
import io.temporal.api.enums.v1.EventType;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.api.workflowservice.v1.DescribeWorkflowExecutionRequest;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.env.Environment;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

// The relay on the Temporal dev server and the broker: an Exchange whose record committed gets its Workflow, under
// its Exchange ID, even when the first start fails, and the relay never stops trying (ADR-0024); a Status change
// reaches the Status topic, and a request the topic of the service that acts on it, keyed by the Exchange ID
// (ADR-0014). Until
// the relay has run, Temporal knows no Workflow by that ID. The starter is spied on only to make a
// start fail once; everything else runs for real.
class ExchangeOutboxHandlerIntegrationTest extends FullContextIntegrationTest {

  private static final Duration RELAYED_WITHIN = Duration.ofSeconds(20);

  private final ExchangeCommandHandler commandHandler;
  private final WorkflowClient workflowClient;
  private final OutboxRetryPolicy retryPolicy;
  private final ExchangeQueryHandler queryHandler;
  private final String kafkaBrokers;
  private final String statusTopic;
  private final String postingTopic;
  private final String screeningTopic;
  private final String transferTopic;
  private final String watchTopic;
  private final String orderTopic;
  private final String withdrawTopic;
  private final String releaseTopic;
  private final ExchangeRepository exchanges;

  @MockitoSpyBean
  private TemporalWorkflowStarter workflowStarter;

  @Autowired
  ExchangeOutboxHandlerIntegrationTest(ObjectMapper objectMapper, ExchangeCommandHandler commandHandler,
    WorkflowClient workflowClient, @Qualifier("outboxRetryPolicy") OutboxRetryPolicy retryPolicy,
    ExchangeQueryHandler queryHandler, Environment environment, EventRouting routing, ExchangeRepository exchanges) {
    super(objectMapper);
    this.commandHandler = commandHandler;
    this.workflowClient = workflowClient;
    this.retryPolicy = retryPolicy;
    this.queryHandler = queryHandler;
    this.kafkaBrokers = Objects.requireNonNull(environment.getProperty(TestcontainersConfiguration.KAFKA_BROKERS));
    this.statusTopic = routing.outputFor(ExchangeStatusChangedEvent.class).destination();
    this.postingTopic = routing.outputFor(PostingRequestedEvent.class).destination();
    this.screeningTopic = routing.outputFor(DepositScreeningRequest.class).destination();
    this.transferTopic = routing.outputFor(RequestTransferCommand.class).destination();
    this.watchTopic = routing.outputFor(WatchDepositCommand.class).destination();
    this.orderTopic = routing.outputFor(PlaceVenueOrderCommand.class).destination();
    this.withdrawTopic = routing.outputFor(WithdrawCommand.class).destination();
    this.releaseTopic = routing.outputFor(ReleaseDepositAddressCommand.class).destination();
    this.exchanges = exchanges;
  }

  @Test
  void shouldStartTheWorkflowOfACreatedExchangeUnderItsExchangeId() {
    // given
    var created = uniqueNewExchange();

    // when
    commandHandler.create(created);

    // then
    await().atMost(RELAYED_WITHIN).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .untilAsserted(() -> assertThat(status(created.exchangeId()))
        .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING));
  }

  @Test
  void shouldTryAFailedStartAgain() {
    // given
    var created = uniqueNewExchange();
    // The deadline comes from the service's clock; the matcher ignores instants.
    var start = new ExchangeWorkflowStart(created.exchangeId(), Instant.EPOCH);
    willThrow(new IllegalStateException("Temporal unreachable")).willCallRealMethod().given(workflowStarter)
      .start(argThatIsEqualIgnoringTimestamps(start));

    // when
    commandHandler.create(created);

    // then
    await().atMost(RELAYED_WITHIN).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .untilAsserted(() -> assertThat(status(created.exchangeId()))
        .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING));
    then(workflowStarter).should(atLeast(2)).start(argThatIsEqualIgnoringTimestamps(start));
  }

  @Test
  void shouldPublishAStatusChangeOnTheStatusTopicKeyedByTheExchangeId() {
    // given
    var created = uniqueNewExchange();
    commandHandler.create(created);
    var key = created.exchangeId().toString();

    // when
    commandHandler.recordDeposit(created.exchangeId(), seenDeposit(0));

    // then
    try (var topic = new KafkaTestTopic(kafkaBrokers, statusTopic)) {
      var published = topic.await(record -> key.equals(record.key()), 1, RELAYED_WITHIN);
      var changedAt = queryHandler.get(created.exchangeId()).stageHistory().getLast().changedAt().toInstant();
      assertThat(published).singleElement()
        .extracting(record -> objectMapper.readValue(record.value(), ExchangeStatusChangedEvent.class))
        .isEqualTo(confirmingStatusChanged(created.exchangeId(), changedAt));
    }
  }

  @Test
  void shouldPublishTheDepositReceivedPostingOnLedgerServicesRequestTopicKeyedByTheExchangeId() {
    // given
    var created = uniqueNewExchange();
    commandHandler.create(created);
    commandHandler.recordDeposit(created.exchangeId(), seenDeposit(2));
    var key = created.exchangeId().toString();

    // when
    commandHandler.requestPosting(created.exchangeId());

    // then
    try (var topic = new KafkaTestTopic(kafkaBrokers, postingTopic)) {
      var published = topic.await(record -> key.equals(record.key()), 1, RELAYED_WITHIN);
      assertThat(published).singleElement()
        .extracting(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class))
        .usingRecursiveComparison()
        .isEqualTo(depositReceivedPosting(created.exchangeId(), "0.5", com.cryptoswap.ledger.api.model.Asset.BTC));
    }
  }

  @Test
  void shouldPublishTheScreeningRequestOnComplianceServicesRequestTopicKeyedByTheExchangeId() {
    // given
    var created = uniqueNewExchange();
    commandHandler.create(created);
    commandHandler.recordDeposit(created.exchangeId(), seenDeposit(2));
    commandHandler.requestPosting(created.exchangeId());
    commandHandler.applyPosting(created.exchangeId(), PostingOutcome.POSTED);
    var key = created.exchangeId().toString();
    var depositAddress = queryHandler.get(created.exchangeId()).depositAddress();

    // when
    commandHandler.requestScreening(created.exchangeId());

    // then
    try (var topic = new KafkaTestTopic(kafkaBrokers, screeningTopic)) {
      var published = topic.await(record -> key.equals(record.key()), 1, RELAYED_WITHIN);
      assertThat(published).singleElement()
        .extracting(record -> objectMapper.readValue(record.value(), DepositScreeningRequest.class))
        .usingRecursiveComparison()
        .isEqualTo(depositScreeningRequest(created.exchangeId(), depositAddress, SOME_TRANSACTION_HASH, "0.5",
          com.cryptoswap.compliance.api.model.Asset.BTC));
    }
  }

  @Test
  void shouldPublishTheSweepRequestOnCustodyServicesRequestTopicKeyedByTheExchangeId() {
    // given
    var created = screenedClear();
    var key = created.toString();

    // when
    commandHandler.requestSweep(created, SOME_FUNDING_ADDRESS);

    // then
    try (var topic = new KafkaTestTopic(kafkaBrokers, transferTopic)) {
      var published = topic.await(record -> key.equals(record.key()), 1, RELAYED_WITHIN);
      assertThat(published).singleElement()
        .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
        .usingRecursiveComparison()
        .isEqualTo(sweepRequest(created, AssetCode.BTC, "0.5", SOME_FUNDING_ADDRESS));
    }
  }

  @Test
  void shouldPublishTheWatchRequestOnVenueServicesCommandTopicKeyedByTheExchangeId() {
    // given
    var created = screenedClear();
    commandHandler.requestSweep(created, SOME_FUNDING_ADDRESS);
    commandHandler.applySweep(created, COMPLETED_SWEEP);
    var key = created.toString();

    // when
    commandHandler.requestVenueCredit(created);

    // then
    try (var topic = new KafkaTestTopic(kafkaBrokers, watchTopic)) {
      var published = topic.await(record -> key.equals(record.key()), 1, RELAYED_WITHIN);
      assertThat(published).singleElement()
        .extracting(record -> objectMapper.readValue(record.value(), WatchDepositCommand.class))
        .isEqualTo(watchRequest(created, com.cryptoswap.venue.api.model.Asset.BTC, SOME_SWEEP_HASH));
    }
  }

  @Test
  void shouldPublishTheVenueOrderOnVenueServicesOrderTopicKeyedByTheExchangeId() {
    // given
    var created = sweepPosted();
    var key = created.toString();

    // when
    commandHandler.requestVenueOrder(created, 1);

    // then
    try (var topic = new KafkaTestTopic(kafkaBrokers, orderTopic)) {
      var published = topic.await(record -> key.equals(record.key()), 1, RELAYED_WITHIN);
      assertThat(published).singleElement()
        .extracting(record -> objectMapper.readValue(record.value(), PlaceVenueOrderCommand.class))
        .isEqualTo(placeOrderCommand(created, 1, "0.5"));
    }
  }

  @Test
  void shouldPublishTheVenueOrdersPostingOnLedgerServicesRequestTopicKeyedByTheExchangeId() {
    // given
    var created = sweepPosted();
    commandHandler.requestVenueOrder(created, 1);
    commandHandler.applyVenueOrder(created, 1, PART_FILLED_ORDER);
    var reference = venueOrderPostingReference(created, 1);
    var expected = venueOrderPosting(created, 1, List.of(
      debit(Account.OWED_TO_GUESTS, LedgerAsset.BTC, "0.3"), credit(Account.VENUE, LedgerAsset.BTC, "0.3"),
      debit(Account.VENUE, LedgerAsset.ETH, "4.8"), credit(Account.OWED_TO_GUESTS, LedgerAsset.ETH, "4.8"),
      debit(Account.VENUE_FEES, LedgerAsset.ETH, "0.0048"), credit(Account.VENUE, LedgerAsset.ETH, "0.0048"),
      debit(Account.OWED_TO_GUESTS, LedgerAsset.BTC, "0.01"), credit(Account.MARGIN, LedgerAsset.BTC, "0.01")));

    // when
    commandHandler.requestVenueOrderPosting(created, 1);

    // then
    try (var topic = new KafkaTestTopic(kafkaBrokers, postingTopic)) {
      var published = topic.await(record -> created.toString().equals(record.key())
        && record.value().contains(reference), 1, RELAYED_WITHIN);
      assertThat(published).singleElement()
        .extracting(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class))
        .usingRecursiveComparison()
        .isEqualTo(expected);
    }
  }

  // With the service's Margin of 0.005: 8.1234 ETH less the 0.0081234 ETH Venue fee, times 0.995, rounded down.
  @Test
  void shouldPublishThePayoutOnVenueServicesWithdrawTopicKeyedByTheExchangeId() {
    // given
    var created = converted();
    var key = created.toString();

    // when
    commandHandler.requestPayout(created);

    // then
    try (var topic = new KafkaTestTopic(kafkaBrokers, withdrawTopic)) {
      var published = topic.await(record -> key.equals(record.key()), 1, RELAYED_WITHIN);
      assertThat(published).singleElement()
        .extracting(record -> objectMapper.readValue(record.value(), WithdrawCommand.class))
        .isEqualTo(withdrawCommand(created, "8.07470021", SOME_RECIPIENT_ADDRESS));
    }
  }

  @Test
  void shouldPublishTheReleaseOnCustodyServicesReleaseTopicKeyedByTheExchangeId() {
    // given
    var cooled = exchanges.save(uniqueCooledExchange()).publicId();
    var key = cooled.toString();

    // when
    commandHandler.releaseAddress(cooled);

    // then
    assertThat(releaseTopic).isEqualTo(CustodyTopics.DEPOSIT_ADDRESS_RELEASES);
    try (var topic = new KafkaTestTopic(kafkaBrokers, releaseTopic)) {
      var published = topic.await(record -> key.equals(record.key()), 1, RELAYED_WITHIN);
      assertThat(published).singleElement()
        .extracting(record -> objectMapper.readValue(record.value(), ReleaseDepositAddressCommand.class))
        .isEqualTo(releaseDepositAddressCommand(cooled));
    }
  }

  @Test
  void shouldPublishThePayoutsPostingOnLedgerServicesRequestTopicKeyedByTheExchangeId() {
    // given
    var created = converted();
    commandHandler.requestPayout(created);
    commandHandler.applyPayout(created, COMPLETED_PAYOUT);
    var reference = payoutPostingReference(created);

    // when
    commandHandler.requestPayoutPosting(created);

    // then
    try (var topic = new KafkaTestTopic(kafkaBrokers, postingTopic)) {
      var published = topic.await(record -> created.toString().equals(record.key())
        && record.value().contains(reference), 1, RELAYED_WITHIN);
      assertThat(published).singleElement()
        .extracting(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class))
        .usingRecursiveComparison()
        .isEqualTo(payoutPosting(created, "8.07430021", "0.0004", "0.0081234", "0.04057639"));
    }
  }

  // 0.5 BTC received outside the limits: 0.4999 BTC sent back to the Refund Address, the 0.0001 BTC estimate withheld.
  @Test
  void shouldPublishTheRefundOnCustodyServicesRequestTopicKeyedByTheExchangeId() {
    // given
    var created = screenedClear();
    var key = created.toString();

    // when
    commandHandler.requestRefund(created, SOME_REFUND_REASON, SOME_REFUND_FEE_ESTIMATE);

    // then
    try (var topic = new KafkaTestTopic(kafkaBrokers, transferTopic)) {
      var published = topic.await(record -> key.equals(record.key()), 1, RELAYED_WITHIN);
      assertThat(published).singleElement()
        .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
        .usingRecursiveComparison()
        .isEqualTo(refundRequest(created, AssetCode.BTC, "0.4999", SOME_REFUND_ADDRESS));
    }
  }

  @Test
  void shouldPublishTheRefundsPostingOnLedgerServicesRequestTopicKeyedByTheExchangeId() {
    // given
    var created = screenedClear();
    commandHandler.requestRefund(created, SOME_REFUND_REASON, SOME_REFUND_FEE_ESTIMATE);
    commandHandler.applyRefund(created, COMPLETED_REFUND);
    var reference = refundPostingReference(created);

    // when
    commandHandler.requestRefundPosting(created);

    // then
    try (var topic = new KafkaTestTopic(kafkaBrokers, postingTopic)) {
      var published = topic.await(record -> created.toString().equals(record.key())
        && record.value().contains(reference), 1, RELAYED_WITHIN);
      assertThat(published).singleElement()
        .extracting(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class))
        .usingRecursiveComparison()
        .isEqualTo(refundPosting(created, LedgerAsset.BTC, "0.5", "0.4999", "0.0001", "0.00009"));
    }
  }

  // The Guest gave the Refund Address of an Exchange in Refund Pending: its Workflow is signalled once the address
  // commits (#31).
  @Test
  void shouldSignalTheWorkflowThatTheRefundAddressWasGiven() {
    // given
    var created = screenedClear(uniqueNewExchangeWithoutRefundAddress());
    commandHandler.stopWithoutRefundAddress(created, SOME_REFUND_REASON);

    // when
    commandHandler.giveRefundAddress(created, SOME_REFUND_ADDRESS, SOME_REFUND_ADDRESS_KEY);

    // then
    await().atMost(RELAYED_WITHIN).ignoreExceptionsInstanceOf(StatusRuntimeException.class)
      .untilAsserted(() -> assertThat(signalsTo(created)).contains("refundAddressGiven"));
  }

  // An Exchange whose swept 0.5 BTC sold in full in one Venue Order, recorded in the Ledger.
  private UUID converted() {
    var created = sweepPosted();
    commandHandler.requestVenueOrder(created, 1);
    commandHandler.applyVenueOrder(created, 1, FILLED_ORDER);
    commandHandler.requestVenueOrderPosting(created, 1);
    commandHandler.applyVenueOrderPosting(created, 1, PostingOutcome.POSTED);
    return created;
  }

  // An Exchange screened clear whose 0.5 BTC was swept to the Venue, credited there and recorded in the Ledger.
  private UUID sweepPosted() {
    var created = screenedClear();
    commandHandler.requestSweep(created, SOME_FUNDING_ADDRESS);
    commandHandler.applySweep(created, COMPLETED_SWEEP);
    commandHandler.requestVenueCredit(created);
    commandHandler.applyVenueCredit(created);
    commandHandler.requestSweepPosting(created);
    commandHandler.applySweepPosting(created, PostingOutcome.POSTED);
    return created;
  }

  private static final class LedgerAsset {

    static final com.cryptoswap.ledger.api.model.Asset BTC = com.cryptoswap.ledger.api.model.Asset.BTC;
    static final com.cryptoswap.ledger.api.model.Asset ETH = com.cryptoswap.ledger.api.model.Asset.ETH;
  }

  // A created Exchange whose 0.5 BTC deposit is confirmed, recorded and screened clear, as the Workflow's Activities
  // leave it.
  private UUID screenedClear() {
    return screenedClear(uniqueNewExchange());
  }

  private UUID screenedClear(NewExchange created) {
    commandHandler.create(created);
    commandHandler.recordDeposit(created.exchangeId(), seenDeposit(2));
    commandHandler.requestPosting(created.exchangeId());
    commandHandler.applyPosting(created.exchangeId(), PostingOutcome.POSTED);
    commandHandler.requestScreening(created.exchangeId());
    commandHandler.applyScreening(created.exchangeId(), ScreeningDecision.PROCEED);
    return created.exchangeId();
  }

  @Test
  void shouldNeverGiveUpAStart() {
    // when
    var actual = new Retries(retryPolicy.maxRetries(),
      Math.round(retryPolicy.nextDelay(Integer.MAX_VALUE).toMillis() / 1000.0));

    // then: as many tries as Namastack counts, a minute apart at most (the jitter is 200 ms)
    assertThat(actual).isEqualTo(new Retries(Integer.MAX_VALUE, 60));
  }

  private record Retries(int maxRetries, long longestWaitSeconds) {
  }

  private List<String> signalsTo(UUID exchangeId) {
    return workflowClient.fetchHistory(exchangeId.toString()).getEvents().stream()
      .filter(event -> event.getEventType() == EventType.EVENT_TYPE_WORKFLOW_EXECUTION_SIGNALED)
      .map(event -> event.getWorkflowExecutionSignaledEventAttributes().getSignalName())
      .toList();
  }

  private WorkflowExecutionStatus status(UUID exchangeId) {
    var request = DescribeWorkflowExecutionRequest.newBuilder()
      .setNamespace(workflowClient.getOptions().getNamespace())
      .setExecution(WorkflowExecution.newBuilder().setWorkflowId(exchangeId.toString()))
      .build();
    return workflowClient.getWorkflowServiceStubs().blockingStub().describeWorkflowExecution(request)
      .getWorkflowExecutionInfo().getStatus();
  }
}
