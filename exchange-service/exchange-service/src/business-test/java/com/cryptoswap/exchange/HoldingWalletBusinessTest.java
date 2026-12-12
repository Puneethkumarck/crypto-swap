package com.cryptoswap.exchange;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.completed;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.failed;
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
import static com.cryptoswap.exchange.test.RestControllerAbstractTest.apiError;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_REASON;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HOLDING_MOVE_HASH;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingMoveRequest;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingPosting;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.holdingRefundRequest;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.RefundFixtures.SOME_REFUND_HASH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.ReleaseDepositAddressCommand;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.CreateExchangeRequest;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.api.model.HeldRefundAddressDecisionRequest;
import com.cryptoswap.exchange.api.model.HeldRefundAddressOutcome;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.RefundResponse;
import com.cryptoswap.exchange.api.model.RefundState;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.SettledExchange;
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
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {
  "application.exchange.holding-move-delay=PT5S",
  "application.exchange.deposit-address-cooldown=PT3S"})
class HoldingWalletBusinessTest extends BusinessTest {

  private static final Duration TIMERS = Duration.ofSeconds(60);

  private static final VenueQuoteResponse LOWER_MAXIMUM_QUOTE = new VenueQuoteResponse(
    com.cryptoswap.venue.api.model.Asset.BTC, com.cryptoswap.venue.api.model.Asset.ETH, "20",
    new CryptoAmountResponse("0.0001", com.cryptoswap.venue.api.model.Asset.BTC),
    new CryptoAmountResponse("0.1", com.cryptoswap.venue.api.model.Asset.BTC), "0.001",
    new CryptoAmountResponse("0.001", com.cryptoswap.venue.api.model.Asset.ETH));

  private static final CreateExchangeRequest WITHOUT_REFUND_ADDRESS = createExchangeRequestBuilder().refundAddress(null)
    .build();

  private record Refusal(int httpStatus, ApiError error) {
  }

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;
  private final JdbcTemplate jdbcTemplate;

  private KafkaTestProducer otherServices;
  private KafkaTestTopic statusTopic;
  private KafkaTestTopic postingTopic;
  private KafkaTestTopic screeningTopic;
  private KafkaTestTopic transferTopic;
  private KafkaTestTopic releaseTopic;
  private ExchangeBusinessTestHelper helper;
  private SettledExchange settledExchange;

  @Autowired
  HoldingWalletBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
    Environment environment, EventRouting routing, JdbcTemplate jdbcTemplate) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
    this.jdbcTemplate = jdbcTemplate;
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
    settledExchange = new SettledExchange(context.kafkaBrokers(), workflowClient, jdbcTemplate);
  }

  @AfterEach
  void closeTopics() {
    settledExchange.close();
    releaseTopic.close();
    transferTopic.close();
    screeningTopic.close();
    postingTopic.close();
    statusTopic.close();
    otherServices.close();
  }

  @Test
  void shouldMoveAnUnclaimedDepositToTheHoldingWalletReleaseTheAddressAndRefundALaterClaimOnceAnOperatorReleasesIt()
    throws Exception {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    var created = refundPending();
    helper.publishRefundAddressCleared(created);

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

    // when
    var held = exchangeServiceClient.giveRefundAddress(created.exchangeId(), UUID.randomUUID().toString(),
      REFUND_ADDRESS_REQUEST);

    // then
    assertThat(held).isEqualTo(answer(created, ExchangeStatus.REFUND_PENDING,
      refundResponse(RefundState.ADDRESS_HELD)));

    // when
    var released = decide(created, "business-held-release", HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS);
    var refund = transferTopic.await(keyedBy(created), 2, PATIENCE).getLast();
    otherServices.send(context.transferResults(), created.exchangeId().toString(), objectMapper.writeValueAsString(
      completed(holdingRefundRequest(created.exchangeId(), AssetCode.BTC, "0.4998", SOME_REFUND_ADDRESS),
        SOME_REFUND_HASH, new BigDecimal("0.00008"), AssetCode.BTC)));
    helper.publishPosted(objectMapper.readValue(postingTopic.await(postingOf(created, "REFUND_POSTING_TRIGGERED"), 1,
      PATIENCE).getFirst().value(), PostingRequestedEvent.class));

    // then
    assertThat(released.statusCode()).as(released.body()).isEqualTo(200);
    assertThat(objectMapper.readValue(refund.value(), RequestTransferCommand.class))
      .isEqualTo(holdingRefundRequest(created.exchangeId(), AssetCode.BTC, "0.4998", SOME_REFUND_ADDRESS));
    helper.awaitAnswer(answer(created, ExchangeStatus.REFUNDED, refundResponse(RefundState.REFUNDED, "0.4998",
      SOME_REFUND_HASH)));
    await().atMost(PATIENCE).until(
      () -> helper.workflowStatus(created.exchangeId()) == WorkflowExecutionStatus.WORKFLOW_EXECUTION_STATUS_COMPLETED);
    settledExchange.await(created, PATIENCE);
    assertThat(releaseTopic.readToEnd(keyedBy(created))).hasSize(1);
    assertThat(helper.statusChanges(statusTopic.readToEnd(keyedBy(created))))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        refundPendingStatusChanged(created.exchangeId(), Instant.EPOCH),
        refundedStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  @Test
  void shouldRefundFromTheDepositAddressAnAddressReleasedAfterAFailedMove() throws Exception {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    var created = refundPending();
    helper.publishRefundAddressCleared(created);
    transferTopic.await(keyedBy(created), 1, TIMERS);
    var held = exchangeServiceClient.giveRefundAddress(created.exchangeId(), UUID.randomUUID().toString(),
      REFUND_ADDRESS_REQUEST);
    otherServices.send(context.transferResults(), created.exchangeId().toString(), objectMapper.writeValueAsString(
      failed(holdingMoveRequest(created.exchangeId(), AssetCode.BTC, "0.4999"), "400 InsufficientBalance")));
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(exchangeServiceClient.exchange(created.exchangeId())
      .delayed()).isTrue());
    var heldAfterTheFailedMove = exchangeServiceClient.exchange(created.exchangeId()).refund();

    // when
    var released = decide(created, "business-held-release-failed-move", HeldRefundAddressOutcome.RELEASE,
      SOME_REFUND_ADDRESS);

    // then
    assertThat(held.refund()).extracting(RefundResponse::state).isEqualTo(RefundState.ADDRESS_HELD);
    assertThat(heldAfterTheFailedMove).extracting(RefundResponse::state).isEqualTo(RefundState.ADDRESS_HELD);
    assertThat(released.statusCode()).as(released.body()).isEqualTo(200);
    var refund = objectMapper.readValue(transferTopic.await(keyedBy(created), 2, PATIENCE).getLast().value(),
      RequestTransferCommand.class);
    assertThat(refund).extracting(RequestTransferCommand::purpose, RequestTransferCommand::destinationAddress)
      .containsExactly(TransferPurpose.REFUND, SOME_REFUND_ADDRESS);
    assertThat(exchangeServiceClient.exchange(created.exchangeId()).refund()).extracting(RefundResponse::state)
      .isNotEqualTo(RefundState.ADDRESS_HELD);
  }

  @Test
  void shouldAskForARefundAddressAgainOnceAnOperatorRefusesALateOne() throws Exception {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    givenEveryCheckPasses();
    var created = movedToTheHoldingWallet();
    var key = UUID.randomUUID().toString();
    exchangeServiceClient.giveRefundAddress(created.exchangeId(), key, REFUND_ADDRESS_REQUEST);

    // when
    var refused = decide(created, "business-held-refuse", HeldRefundAddressOutcome.REFUSE, SOME_REFUND_ADDRESS);

    // then
    assertThat(refused.statusCode()).as(refused.body()).isEqualTo(200);
    assertThat(exchangeServiceClient.exchange(created.exchangeId()))
      .isEqualTo(answer(created, ExchangeStatus.REFUND_PENDING, refundResponse(RefundState.NO_REFUND_ADDRESS)));

    // when
    var staleRelease = decide(created, "business-held-stale", HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS);
    var heldAgain = exchangeServiceClient.giveRefundAddress(created.exchangeId(), key, REFUND_ADDRESS_REQUEST);

    // then
    assertThat(heldAgain).isEqualTo(answer(created, ExchangeStatus.REFUND_PENDING,
      refundResponse(RefundState.ADDRESS_HELD)));
    assertThat(new Refusal(staleRelease.statusCode(), objectMapper.readValue(staleRelease.body(), ApiError.class)))
      .isEqualTo(new Refusal(409, apiError(HttpStatus.CONFLICT, ErrorCodes.HELD_REFUND_ADDRESS_NOT_OPEN,
        "Exchange %s holds no such Refund Address for an operator's decision".formatted(created.exchangeId()))));
    assertThat(transferTopic.readToEnd(keyedBy(created)))
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class))
      .containsExactly(holdingMoveRequest(created.exchangeId(), AssetCode.BTC, "0.4999"));
  }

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
    settledExchange.await(created, PATIENCE);
    assertThat(transferTopic.readToEnd(keyedBy(created))).isEmpty();
    assertThat(helper.statusChanges(statusTopic.readToEnd(keyedBy(created))))
      .usingRecursiveFieldByFieldElementComparatorIgnoringFields("changedAt")
      .containsExactly(confirmingStatusChanged(created.exchangeId(), Instant.EPOCH),
        refundPendingStatusChanged(created.exchangeId(), Instant.EPOCH),
        failedStatusChanged(created.exchangeId(), Instant.EPOCH));
  }

  private ExchangeResponse movedToTheHoldingWallet() {
    var created = refundPending();
    transferTopic.await(keyedBy(created), 1, TIMERS);
    otherServices.send(context.transferResults(), created.exchangeId().toString(), objectMapper.writeValueAsString(
      completed(holdingMoveRequest(created.exchangeId(), AssetCode.BTC, "0.4999"), SOME_HOLDING_MOVE_HASH,
        new BigDecimal("0.00009"), AssetCode.BTC)));
    helper.publishPosted(objectMapper.readValue(postingTopic.await(postingOf(created, "HOLDING_POSTING_TRIGGERED"), 1,
      PATIENCE).getFirst().value(), PostingRequestedEvent.class));
    releaseTopic.await(keyedBy(created), 1, TIMERS);
    return created;
  }

  private HttpResponse<String> decide(ExchangeResponse created, String key, HeldRefundAddressOutcome outcome,
    String address) throws IOException, InterruptedException {
    var path = OpsRoutes.EXCHANGE_HELD_REFUND_ADDRESS.replace("{exchangeId}", created.exchangeId().toString());
    return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key)
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new HeldRefundAddressDecisionRequest(outcome, address, SOME_HELD_ADDRESS_REASON))))
      .build(), HttpResponse.BodyHandlers.ofString());
  }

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
