package com.cryptoswap.exchange;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.completed;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.releaseDepositAddressCommand;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.confirmingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.failedStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.refundPendingStatusChanged;
import static com.cryptoswap.exchange.api.model.ExchangeStatusFixtures.refundedStatusChanged;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.REFUND_ADDRESS_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.createExchangeRequestBuilder;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.refundResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_HASH;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveRequest;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPosting;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingRefundRequest;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.ReleaseDepositAddressCommand;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.exchange.api.model.CreateExchangeRequest;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.api.model.RefundResponse;
import com.cryptoswap.exchange.api.model.RefundState;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.VenueQuoteResponse;
import io.temporal.api.enums.v1.WorkflowExecutionStatus;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Predicate;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.test.context.TestPropertySource;

// An unclaimed deposit moves to the holding wallet (#34, ADR-0004): a deposit outside the limits with no Refund
// Address waits in Refund Pending for the holding-move delay, a few seconds here, so the Workflow's timer fires on the
// Temporal dev server while the test waits. exchange-service then asks custody-service to move the deposit less the
// fee estimate to the holding wallet, records the move in the Ledger once custody-service confirms it, and releases
// the Deposit Address after its cooldown, while the Guest's claim stays open: a Refund Address given later is refunded
// from the holding wallet. The test plays the other services' results on their result topics; venue-service and
// custody-service's reads are WireMock stubs.
@TestPropertySource(properties = {
  "application.exchange.holding-move-delay=PT5S",
  "application.exchange.deposit-address-cooldown=PT3S"})
class HoldingWalletBusinessTest extends BusinessTest {

  private static final Duration QUIET = Duration.ofSeconds(5);
  private static final Duration TIMERS = Duration.ofSeconds(60);

  // The pair's terms once the Venue lowered its maximum to 0.1 BTC, below the deposit.
  private static final VenueQuoteResponse LOWER_MAXIMUM_QUOTE = new VenueQuoteResponse(
    com.cryptoswap.venue.api.model.Asset.BTC, com.cryptoswap.venue.api.model.Asset.ETH, "20",
    new CryptoAmountResponse("0.0001", com.cryptoswap.venue.api.model.Asset.BTC),
    new CryptoAmountResponse("0.1", com.cryptoswap.venue.api.model.Asset.BTC), "0.001",
    new CryptoAmountResponse("0.001", com.cryptoswap.venue.api.model.Asset.ETH));

  private static final CreateExchangeRequest WITHOUT_REFUND_ADDRESS = createExchangeRequestBuilder().refundAddress(null)
    .build();

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;

  private KafkaTestProducer otherServices;
  private KafkaTestTopic statusTopic;
  private KafkaTestTopic postingTopic;
  private KafkaTestTopic screeningTopic;
  private KafkaTestTopic transferTopic;
  private KafkaTestTopic releaseTopic;
  private ExchangeBusinessTestHelper helper;

  @Autowired
  HoldingWalletBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
    Environment environment, EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
  }

  @BeforeEach
  void openTopics() {
    otherServices = new KafkaTestProducer(context.kafkaBrokers());
    statusTopic = new KafkaTestTopic(context.kafkaBrokers(), ExchangeTopics.STATUS_NOTIFICATIONS);
    postingTopic = new KafkaTestTopic(context.kafkaBrokers(), context.postingRequests());
    screeningTopic = new KafkaTestTopic(context.kafkaBrokers(), context.screeningRequests());
    transferTopic = new KafkaTestTopic(context.kafkaBrokers(), context.transferRequests());
    releaseTopic = new KafkaTestTopic(context.kafkaBrokers(), CustodyTopics.DEPOSIT_ADDRESS_RELEASES);
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context,
      otherServices);
  }

  @AfterEach
  void closeTopics() {
    releaseTopic.close();
    transferTopic.close();
    screeningTopic.close();
    postingTopic.close();
    statusTopic.close();
    otherServices.close();
  }

  // The deposit less the fee estimate moves to the holding wallet once the delay ends, the move is recorded as still
  // owed to the Guest, the address is released, and the Workflow keeps waiting; the Guest's later claim is refunded
  // from the holding wallet, less a second fee, and the Exchange reads Refunded.
  @Test
  void shouldMoveAnUnclaimedDepositToTheHoldingWalletReleaseTheAddressAndRefundALaterClaimFromThere() {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    var created = refundPending();

    // when
    var move = transferTopic.await(keyedBy(created), 1, TIMERS).getFirst();
    otherServices.send(context.transferResults(), created.exchangeId().toString(), objectMapper.writeValueAsString(
      completed(holdingMoveRequest(created.exchangeId(), AssetCode.BTC, "0.4999"), SOME_HOLDING_MOVE_HASH,
        new BigDecimal("0.00009"), AssetCode.BTC)));
    var movePosting = objectMapper.readValue(postingTopic.await(postingOf(created, "HOLDING_POSTING_TRIGGERED"), 1,
      PATIENCE).getFirst().value(), PostingRequestedEvent.class);
    helper.publishPosted(movePosting);

    // then
    assertThat(objectMapper.readValue(move.value(), RequestTransferCommand.class))
      .isEqualTo(holdingMoveRequest(created.exchangeId(), AssetCode.BTC, "0.4999"));
    assertThat(movePosting).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(holdingPosting(created.exchangeId(), Asset.BTC, "0.4999", "0.0001", "0.00009"));
    assertThat(releaseTopic.await(keyedBy(created), 1, TIMERS))
      .extracting(release -> objectMapper.readValue(release.value(), ReleaseDepositAddressCommand.class))
      .containsExactly(releaseDepositAddressCommand(created.exchangeId()));
    assertThat(exchangeServiceClient.exchange(created.exchangeId()))
      .isEqualTo(answer(created, ExchangeStatus.REFUND_PENDING, refundResponse(RefundState.NO_REFUND_ADDRESS)));
    assertThat(helper.workflowStatus(created.exchangeId()))
      .isEqualTo(WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_RUNNING);

    // when the Guest claims after the release
    exchangeServiceClient.giveRefundAddress(created.exchangeId(), UUID.randomUUID().toString(),
      REFUND_ADDRESS_REQUEST);
    var refund = transferTopic.await(keyedBy(created), 2, PATIENCE).getLast();
    otherServices.send(context.transferResults(), created.exchangeId().toString(), objectMapper.writeValueAsString(
      completed(holdingRefundRequest(created.exchangeId(), AssetCode.BTC, "0.4998", SOME_REFUND_ADDRESS),
        SOME_REFUND_HASH, new BigDecimal("0.00008"), AssetCode.BTC)));
    helper.publishPosted(objectMapper.readValue(postingTopic.await(postingOf(created, "REFUND_POSTING_TRIGGERED"), 1,
      PATIENCE).getFirst().value(), PostingRequestedEvent.class));

    // then it is refunded from the holding wallet, with no second release
    assertThat(objectMapper.readValue(refund.value(), RequestTransferCommand.class))
      .isEqualTo(holdingRefundRequest(created.exchangeId(), AssetCode.BTC, "0.4998", SOME_REFUND_ADDRESS));
    helper.awaitAnswer(answer(created, ExchangeStatus.REFUNDED, refundResponse(RefundState.REFUNDED, "0.4998",
      SOME_REFUND_HASH)));
    await().atMost(PATIENCE).until(
      () -> helper.workflowStatus(created.exchangeId()) == WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED);
    assertThat(releaseTopic.readFor(keyedBy(created), QUIET)).hasSize(1);
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        refundPendingStatusChanged(created.exchangeId(), Instant.EPOCH),
        refundedStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  // A deposit no larger than twice the fee estimate is not moved: the Exchange reads Failed with nothing to refund, and
  // its address is released.
  @Test
  void shouldMoveNothingAndReleaseTheAddressWhenTheDepositIsNoLargerThanBothFees() {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.25")));
    givenEveryCheckPasses();

    // when
    var created = refundPending();

    // then
    helper.awaitAnswer(answer(created, ExchangeStatus.FAILED, refundResponse(RefundState.NOTHING_TO_REFUND)), TIMERS);
    assertThat(releaseTopic.await(keyedBy(created), 1, TIMERS)).hasSize(1);
    assertThat(transferTopic.readFor(keyedBy(created), QUIET)).isEmpty();
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), QUIET)))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        refundPendingStatusChanged(created.exchangeId(), Instant.EPOCH),
        failedStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  // An Exchange whose deposit, outside the limits, is screened clear with no Refund Address on file, waiting in Refund
  // Pending; its holding-move timer is running.
  private ExchangeResponse refundPending() {
    var created = helper.createdWithRunningWorkflow(WITHOUT_REFUND_ADDRESS);
    venueService.stubQuote(LOWER_MAXIMUM_QUOTE);
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishPosted(created);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishDecision(created, Decision.PROCEED);
    helper.awaitAnswer(answer(created, ExchangeStatus.REFUND_PENDING, refundResponse(RefundState.NO_REFUND_ADDRESS)));
    return created;
  }

  private static ExchangeResponse answer(ExchangeResponse created, ExchangeStatus status,
    RefundResponse refund) {
    return refundExchangeResponse(created.exchangeId(), created.depositDeadline(), SOME_TRANSACTION_HASH, status,
      refund, false);
  }

  private Predicate<ConsumerRecord<String, String>> postingOf(ExchangeResponse created, String stage) {
    var reference = created.exchangeId() + ":" + stage;
    return record -> keyedBy(created).test(record)
      && objectMapper.readValue(record.value(), PostingRequestedEvent.class).reference().equals(reference);
  }
}
