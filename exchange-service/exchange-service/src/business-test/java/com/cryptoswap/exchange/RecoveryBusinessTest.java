package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.REFUND_ADDRESS_REQUEST;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.createExchangeRequestBuilder;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.exchangingExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.finishedExchangeResponse;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.sendingExchangeResponse;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSACTION_HASH;
import static com.cryptoswap.exchange.test.fixtures.DepositPostingFixtures.postingReference;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.SOME_PAYOUT_HASH;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.failedWithdrawal;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostingReference;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutReference;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.addressScreeningRequest;
import static com.cryptoswap.exchange.test.fixtures.RefundScreeningFixtures.refundScreeningReference;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepPostingReference;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.failedOrderResult;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.partFilledOrderResult;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.sellBackCommand;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.sellBackResult;
import static com.cryptoswap.exchange.test.fixtures.VenueOrderFixtures.venueOrderPostingReference;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static com.cryptoswap.venue.api.model.VenueOrderContractFixtures.amountOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.AddressScreeningRequest;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.api.model.CreateExchangeRequest;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.FailedReason;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.RecoveryAction;
import com.cryptoswap.exchange.api.model.RecoveryOrderRequest;
import com.cryptoswap.exchange.api.model.RefundResponse;
import com.cryptoswap.exchange.api.model.RefundState;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.api.model.WriteOffResponse;
import com.cryptoswap.exchange.api.model.WriteOffStatus;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.common.WriteOffBusinessTestHelper;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.venue.api.model.CryptoAmountResponse;
import com.cryptoswap.venue.api.model.PlaceVenueOrderCommand;
import com.cryptoswap.venue.api.model.WithdrawCommand;
import com.cryptoswap.venue.api.model.WithdrawalOutcome;
import com.cryptoswap.venue.api.model.WithdrawalSettledEvent;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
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
import org.springframework.http.MediaType;

class RecoveryBusinessTest extends BusinessTest {

  private static final String REASON = "Checked with the Venue, trying again";
  private static final CreateExchangeRequest WITHOUT_REFUND_ADDRESS = createExchangeRequestBuilder().refundAddress(null)
    .build();

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;

  private KafkaTestProducer otherServices;
  private KafkaTestTopic postingTopic;
  private KafkaTestTopic screeningTopic;
  private KafkaTestTopic transferTopic;
  private KafkaTestTopic watchTopic;
  private KafkaTestTopic orderTopic;
  private KafkaTestTopic withdrawTopic;
  private KafkaTestTopic addressScreeningTopic;
  private ExchangeBusinessTestHelper helper;
  private WriteOffBusinessTestHelper writeOffs;

  @Autowired
  RecoveryBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
    Environment environment, EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
  }

  @BeforeEach
  void openTopics() {
    otherServices = new KafkaTestProducer(context.kafkaBrokers());
    postingTopic = new KafkaTestTopic(context.kafkaBrokers(), context.postingRequests());
    screeningTopic = new KafkaTestTopic(context.kafkaBrokers(), context.screeningRequests());
    transferTopic = new KafkaTestTopic(context.kafkaBrokers(), context.transferRequests());
    watchTopic = new KafkaTestTopic(context.kafkaBrokers(), context.watchRequests());
    orderTopic = new KafkaTestTopic(context.kafkaBrokers(), context.orderRequests());
    withdrawTopic = new KafkaTestTopic(context.kafkaBrokers(), context.withdrawRequests());
    addressScreeningTopic = new KafkaTestTopic(context.kafkaBrokers(), context.addressScreeningRequests());
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context,
      otherServices);
    writeOffs = new WriteOffBusinessTestHelper(serviceUrl, objectMapper);
    givenEveryCheckPasses();
    givenTheVenueGivesItsFundingAddress();
  }

  @AfterEach
  void closeTopics() {
    addressScreeningTopic.close();
    withdrawTopic.close();
    orderTopic.close();
    watchTopic.close();
    transferTopic.close();
    screeningTopic.close();
    postingTopic.close();
    otherServices.close();
  }

  @Test
  void shouldPostTheSweepUnderTheSecondReferenceOnceAnOperatorRetriesARefusal() throws Exception {
    // given
    var created = sweepPostingRequested(helper.createdWithRunningWorkflow());
    helper.publishRefused(postingWith(created, sweepPostingReference(created.exchangeId())));
    helper.awaitAnswer(exchangingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, true));

    // when
    var actual = order(created, "business-retry-sweep", RecoveryAction.RETRY);

    // then
    assertThat(actual.statusCode()).as(actual.body()).isEqualTo(200);
    helper.publishPosted(postingWith(created, sweepPostingReference(created.exchangeId()) + ":2"));
    orderTopic.await(keyedBy(created), 1, PATIENCE);
    helper.awaitAnswer(exchangingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, false));
  }

  @Test
  void shouldPostTheDepositUnderTheSecondReferenceOnceAnOperatorRetriesARefusal() throws Exception {
    // given
    var created = helper.createdWithRunningWorkflow();
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishRefused(created);
    awaitDelayed(created);

    // when
    var actual = order(created, "business-retry-deposit-posting", RecoveryAction.RETRY);

    // then
    assertThat(actual.statusCode()).as(actual.body()).isEqualTo(200);
    helper.publishPosted(postingWith(created, postingReference(created.exchangeId()) + ":2"));
    assertThat(screeningTopic.await(keyedBy(created), 1, PATIENCE)).hasSize(1);
  }

  @Test
  void shouldRefundTheDepositFromCustodyOnceAnOperatorOrdersARefundAfterAFailedSweep() throws Exception {
    // given
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    var created = helper.createdWithRunningWorkflow();
    helper.publishRefundAddressCleared(created);
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishPosted(created);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishDecision(created, Decision.PROCEED);
    transferTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishSweepFailed(created);
    awaitDelayed(created);

    // when
    var actual = order(created, "business-refund-from-custody", RecoveryAction.REFUND);

    // then
    assertThat(actual.statusCode()).as(actual.body()).isEqualTo(200);
    var refund = objectMapper.readValue(transferTopic.await(keyedBy(created), 2, PATIENCE).getLast().value(),
      RequestTransferCommand.class);
    assertThat(refund).extracting(RequestTransferCommand::purpose, RequestTransferCommand::destinationAddress)
      .containsExactly(TransferPurpose.REFUND, SOME_REFUND_ADDRESS);
    assertThat(actionsOn(created)).extracting(action -> action.get("action").asString())
      .containsExactly(OperatorActionType.REFUND_FROM_CUSTODY.name());
  }

  @Test
  void shouldPayOutUnderTheSecondReferenceOnceAnOperatorRetriesAFailedPayout() throws Exception {
    // given
    var created = payoutRequested();
    helper.publishWithdrawalResult(failedWithdrawal(created.exchangeId(), "8.07470021"));
    helper.awaitAnswer(sendingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, true));
    var secondAttempt = payoutReference(created.exchangeId()) + ":2";

    // when
    var actual = order(created, "business-retry-payout", RecoveryAction.RETRY);

    // then
    assertThat(actual.statusCode()).as(actual.body()).isEqualTo(200);
    assertThat(withdrawalsOf(created, 2)).containsExactly(
      new WithdrawCommand(created.exchangeId(), payoutReference(created.exchangeId()),
        com.cryptoswap.venue.api.model.Asset.ETH, new BigDecimal("8.07470021"), SOME_RECIPIENT_ADDRESS),
      new WithdrawCommand(created.exchangeId(), secondAttempt, com.cryptoswap.venue.api.model.Asset.ETH,
        new BigDecimal("8.07470021"), SOME_RECIPIENT_ADDRESS));
    helper.publishWithdrawalResult(withdrawn(created, secondAttempt, eth("8.07470021"), SOME_RECIPIENT_ADDRESS,
      SOME_PAYOUT_HASH, eth("0.0004")));
    helper.publishPosted(postingWith(created, payoutPostingReference(created.exchangeId())));
    helper.awaitAnswer(finishedExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, SOME_PAYOUT_HASH, "8.07430021"));
  }

  @Test
  void shouldReturnTheSweptAmountToTheRefundAddressOnceAnOperatorOrdersAReturn() throws Exception {
    // given
    var created = orderFailed(helper.createdWithRunningWorkflow());

    // when
    var actual = order(created, "business-return", RecoveryAction.RETURN);

    // then
    assertThat(actual.statusCode()).as(actual.body()).isEqualTo(200);
    assertThat(addressScreeningTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), AddressScreeningRequest.class))
      .containsExactly(addressScreeningRequest(created.exchangeId(), refundScreeningReference(created.exchangeId(),
        1), com.cryptoswap.exchange.domain.common.model.Asset.BTC, SOME_REFUND_ADDRESS));
    var withdrawnBeforeTheDecision = withdrawTopic.readToEnd(keyedBy(created));
    helper.publishRefundAddressCleared(created);
    assertThat(withdrawnBeforeTheDecision).isEmpty();
    assertThat(withdrawalsOf(created, 1)).containsExactly(new WithdrawCommand(created.exchangeId(),
      returnReference(created), com.cryptoswap.venue.api.model.Asset.BTC, new BigDecimal("0.5"), SOME_REFUND_ADDRESS));
    awaitRefund(created, ExchangeStatus.FAILED, new RefundResponse(RefundState.REFUNDING, btc("0.5"), null));
    helper.publishWithdrawalResult(withdrawn(created, returnReference(created), venueBtc("0.5"), SOME_REFUND_ADDRESS,
      SOME_PAYOUT_HASH, venueBtc("0.00002")));
    var posting = postingWith(created, created.exchangeId() + ":VENUE_RETURN_POSTING_TRIGGERED");
    assertThat(posting.entries()).usingRecursiveFieldByFieldElementComparator().containsExactly(
      debit(Account.OWED_TO_GUESTS, Asset.BTC, "0.49998"), credit(Account.VENUE, Asset.BTC, "0.49998"),
      debit(Account.NETWORK_FEES, Asset.BTC, "0.00002"), credit(Account.VENUE, Asset.BTC, "0.00002"),
      debit(Account.OWED_TO_GUESTS, Asset.BTC, "0.00002"), credit(Account.NETWORK_FEES, Asset.BTC, "0.00002"));
    helper.publishPosted(posting);
    awaitRefund(created, ExchangeStatus.REFUNDED, new RefundResponse(RefundState.REFUNDED, btc("0.49998"),
      SOME_PAYOUT_HASH));
  }

  @Test
  void shouldSellBackAConvertedDepositWriteOffItsShortfallAndReturnTheSweptAmount() throws Exception {
    // given
    var created = payoutFailed();

    // when
    var actual = order(created, "business-converted-return", RecoveryAction.RETURN);

    // then
    assertThat(actual.statusCode()).as(actual.body()).isEqualTo(200);
    assertThat(ordersOf(created, 2)).last().isEqualTo(sellBackCommand(created.exchangeId(), 2, "8.1152766"));
    awaitRefund(created, ExchangeStatus.FAILED, new RefundResponse(RefundState.REFUNDING, btc("0.5"), null));
    helper.publishOrderResult(sellBackResult(created.exchangeId(), 2, "8.1152766").build());
    helper.publishPosted(postingWith(created, venueOrderPostingReference(created.exchangeId(), 2)));
    var origin = created.exchangeId() + ":VENUE_RETURN_SHORTFALL";
    var pending = await().atMost(PATIENCE).until(() -> writeOffs.writeOffOf(origin), Optional::isPresent)
      .orElseThrow();
    assertThat(pending).extracting(WriteOffResponse::status, WriteOffResponse::amount)
      .containsExactly(WriteOffStatus.PENDING, btc("0.01"));
    var screenedBeforeTheWriteOff = addressScreeningTopic.readToEnd(keyedBy(created));
    writeOffs.approve(pending.id(), "Covered by the venue's shortfall");
    helper.publishPosted(postingWith(created, pending.id() + ":WRITE_OFF_POSTING_TRIGGERED"));
    assertThat(screenedBeforeTheWriteOff).isEmpty();
    addressScreeningTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishRefundAddressCleared(created);
    assertThat(withdrawalsOf(created, 2)).last().isEqualTo(new WithdrawCommand(created.exchangeId(),
      returnReference(created), com.cryptoswap.venue.api.model.Asset.BTC, new BigDecimal("0.5"), SOME_REFUND_ADDRESS));
    helper.publishWithdrawalResult(withdrawn(created, returnReference(created), venueBtc("0.5"), SOME_REFUND_ADDRESS,
      SOME_PAYOUT_HASH, venueBtc("0.00002")));
    helper.publishPosted(postingWith(created, created.exchangeId() + ":VENUE_RETURN_POSTING_TRIGGERED"));
    awaitRefund(created, ExchangeStatus.REFUNDED, new RefundResponse(RefundState.REFUNDED, btc("0.49998"),
      SOME_PAYOUT_HASH));
  }

  @Test
  void shouldSellBackTheRemainderOnceAnOperatorRetriesAPartFilledSellBack() throws Exception {
    // given
    var created = payoutFailed();
    order(created, "business-part-filled-return", RecoveryAction.RETURN);
    ordersOf(created, 2);
    helper.publishOrderResult(sellBackResult(created.exchangeId(), 2, "8.1152766")
      .sold(amountOf("5", com.cryptoswap.venue.api.model.Asset.ETH))
      .unfilled(amountOf("3.1152766", com.cryptoswap.venue.api.model.Asset.ETH))
      .tradableRemainder(amountOf("3.1152766", com.cryptoswap.venue.api.model.Asset.ETH))
      .proceeds(amountOf("0.3", com.cryptoswap.venue.api.model.Asset.BTC))
      .venueFee(amountOf("0.0003", com.cryptoswap.venue.api.model.Asset.BTC))
      .build());
    helper.publishPosted(postingWith(created, venueOrderPostingReference(created.exchangeId(), 2)));
    awaitDelayed(created);

    // when
    var actual = order(created, "business-part-filled-retry", RecoveryAction.RETRY);

    // then
    assertThat(actual.statusCode()).as(actual.body()).isEqualTo(200);
    assertThat(ordersOf(created, 3)).last().isEqualTo(sellBackCommand(created.exchangeId(), 3, "3.1152766"));
    helper.publishOrderResult(sellBackResult(created.exchangeId(), 3, "3.1152766")
      .proceeds(amountOf("0.2", com.cryptoswap.venue.api.model.Asset.BTC))
      .venueFee(amountOf("0.0002", com.cryptoswap.venue.api.model.Asset.BTC))
      .build());
    helper.publishPosted(postingWith(created, venueOrderPostingReference(created.exchangeId(), 3)));
    assertThat(addressScreeningTopic.await(keyedBy(created), 1, PATIENCE)).hasSize(1);
    assertThat(writeOffs.writeOffOf(created.exchangeId() + ":VENUE_RETURN_SHORTFALL")).isEmpty();
  }

  @Test
  void shouldSellBackAPartConvertedDepositWriteOffItsShortfallAndReturnTheSweptAmount() throws Exception {
    // given
    var created = partConverted();

    // when
    var actual = order(created, "business-part-converted-return", RecoveryAction.RETURN);

    // then
    assertThat(actual.statusCode()).as(actual.body()).isEqualTo(200);
    assertThat(ordersOf(created, 3)).last().isEqualTo(sellBackCommand(created.exchangeId(), 3, "4.7952"));
    awaitRefund(created, ExchangeStatus.FAILED, new RefundResponse(RefundState.REFUNDING, btc("0.5"), null));
    helper.publishOrderResult(sellBackResult(created.exchangeId(), 3, "4.7952")
      .proceeds(amountOf("0.29", com.cryptoswap.venue.api.model.Asset.BTC))
      .venueFee(amountOf("0.00029", com.cryptoswap.venue.api.model.Asset.BTC))
      .build());
    helper.publishPosted(postingWith(created, venueOrderPostingReference(created.exchangeId(), 3)));
    var pending = await().atMost(PATIENCE)
      .until(() -> writeOffs.writeOffOf(created.exchangeId() + ":VENUE_RETURN_SHORTFALL"), Optional::isPresent)
      .orElseThrow();
    assertThat(pending).extracting(WriteOffResponse::status, WriteOffResponse::amount)
      .containsExactly(WriteOffStatus.PENDING, btc("0.02"));
    writeOffs.approve(pending.id(), "Covered by the venue's shortfall");
    helper.publishRefused(postingWith(created, pending.id() + ":WRITE_OFF_POSTING_TRIGGERED"));
    await().atMost(PATIENCE).until(() -> writeOffs.writeOffOf(pending.origin()).orElseThrow().status(),
      WriteOffStatus.POSTING_FAILED::equals);
    assertThat(addressScreeningTopic.readToEnd(keyedBy(created))).isEmpty();
    writeOffs.retryPosting(pending.id(), "Ledger fixed");
    helper.publishPosted(postingWith(created, pending.id() + ":WRITE_OFF_POSTING_TRIGGERED:2"));
    addressScreeningTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishRefundAddressCleared(created);
    assertThat(withdrawalsOf(created, 1)).last().isEqualTo(new WithdrawCommand(created.exchangeId(),
      returnReference(created), com.cryptoswap.venue.api.model.Asset.BTC, new BigDecimal("0.5"), SOME_REFUND_ADDRESS));
    helper.publishWithdrawalResult(withdrawn(created, returnReference(created), venueBtc("0.5"), SOME_REFUND_ADDRESS,
      SOME_PAYOUT_HASH, venueBtc("0.00002")));
    helper.publishPosted(postingWith(created, created.exchangeId() + ":VENUE_RETURN_POSTING_TRIGGERED"));
    awaitRefund(created, ExchangeStatus.REFUNDED, new RefundResponse(RefundState.REFUNDED, btc("0.49998"),
      SOME_PAYOUT_HASH));
  }

  @Test
  void shouldHoldAGuestsAddressForAReturnUntilAnOperatorReleasesIt() throws Exception {
    // given
    var created = orderFailed(helper.createdWithRunningWorkflow(WITHOUT_REFUND_ADDRESS));
    order(created, "business-return-no-address", RecoveryAction.RETURN);
    awaitRefund(created, ExchangeStatus.REFUND_PENDING, new RefundResponse(RefundState.NO_REFUND_ADDRESS, null,
      null));
    exchangeServiceClient.giveRefundAddress(created.exchangeId(), UUID.randomUUID().toString(),
      REFUND_ADDRESS_REQUEST);
    awaitRefund(created, ExchangeStatus.REFUND_PENDING, new RefundResponse(RefundState.ADDRESS_HELD, null, null));

    // when
    var actual = order(created, "business-return-release", RecoveryAction.RETURN);

    // then
    assertThat(actual.statusCode()).as(actual.body()).isEqualTo(200);
    assertThat(addressScreeningTopic.await(keyedBy(created), 1, PATIENCE))
      .extracting(record -> objectMapper.readValue(record.value(), AddressScreeningRequest.class))
      .containsExactly(addressScreeningRequest(created.exchangeId(), refundScreeningReference(created.exchangeId(),
        1), com.cryptoswap.exchange.domain.common.model.Asset.BTC, SOME_REFUND_ADDRESS));
    var withdrawnBeforeTheDecision = withdrawTopic.readToEnd(keyedBy(created));
    helper.publishRefundAddressCleared(created);
    assertThat(withdrawnBeforeTheDecision).isEmpty();
    assertThat(withdrawalsOf(created, 1)).containsExactly(new WithdrawCommand(created.exchangeId(),
      returnReference(created), com.cryptoswap.venue.api.model.Asset.BTC, new BigDecimal("0.5"), SOME_REFUND_ADDRESS));
  }

  @Test
  void shouldWithdrawNothingAndWaitForAnOperatorWhenTheReturnsScreeningIsRefused() throws Exception {
    // given
    var created = orderFailed(helper.createdWithRunningWorkflow());
    order(created, "business-return-refused", RecoveryAction.RETURN);
    addressScreeningTopic.await(keyedBy(created), 1, PATIENCE);

    // when
    helper.publishRefundAddressDecision(created, 1, Decision.REFUSE);

    // then
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(exchangeServiceClient.exchange(created.exchangeId()))
      .extracting(ExchangeResponse::status, ExchangeResponse::delayed)
      .containsExactly(ExchangeStatus.REFUND_PENDING, true));
    assertThat(withdrawTopic.readToEnd(keyedBy(created))).isEmpty();
  }

  @Test
  void shouldRefuseARetryOfAnExchangeThatHasNotStoppedAndReadBackTheActionsTaken() throws Exception {
    // given
    var created = firstOrderRequested(helper.createdWithRunningWorkflow());
    var refused = order(created, "business-retry-early", RecoveryAction.RETRY);
    helper.publishOrderResult(failedOrderResult(created.exchangeId(), 1).build());
    helper.awaitAnswer(exchangingExchangeResponse(created.exchangeId(), created.depositDeadline(),
      SOME_TRANSACTION_HASH, true));
    order(created, "business-retry-late", RecoveryAction.RETRY);

    // when
    var actions = actionsOn(created);

    // then
    assertThat(refused.statusCode()).as(refused.body()).isEqualTo(409);
    assertThat(objectMapper.readTree(refused.body()).get("code").asString()).isEqualTo("CSW-EXC-0037");
    assertThat(actions).extracting(action -> action.get("action").asString())
      .containsExactly(OperatorActionType.RETRY_STEP.name());
    assertThat(orderTopic.await(keyedBy(created), 2, PATIENCE)).hasSize(2);
  }

  private ExchangeResponse sweepPostingRequested(ExchangeResponse created) {
    helper.publishDeposit(created, 2);
    postingTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishPosted(created);
    screeningTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishDecision(created, Decision.PROCEED);
    transferTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishSweepCompleted(created);
    watchTopic.await(keyedBy(created), 1, PATIENCE);
    helper.publishCredited(created);
    return created;
  }

  private ExchangeResponse firstOrderRequested(ExchangeResponse created) {
    sweepPostingRequested(created);
    helper.publishSweepPosted(created);
    orderTopic.await(keyedBy(created), 1, PATIENCE);
    return created;
  }

  private ExchangeResponse orderFailed(ExchangeResponse created) {
    firstOrderRequested(created);
    helper.publishOrderResult(failedOrderResult(created.exchangeId(), 1).build());
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(exchangeServiceClient.exchange(created.exchangeId())
      .delayed()).isTrue());
    return created;
  }

  private ExchangeResponse partConverted() {
    var created = firstOrderRequested(helper.createdWithRunningWorkflow());
    helper.publishOrderResult(partFilledOrderResult(created.exchangeId()).build());
    helper.publishPosted(postingWith(created, venueOrderPostingReference(created.exchangeId(), 1)));
    ordersOf(created, 2);
    helper.publishOrderResult(failedOrderResult(created.exchangeId(), 2).build());
    awaitDelayed(created);
    return created;
  }

  private ExchangeResponse payoutRequested() {
    var created = firstOrderRequested(helper.createdWithRunningWorkflow());
    helper.publishOrderResult(partFilledOrderResult(created.exchangeId())
      .sold(amountOf("0.5", com.cryptoswap.venue.api.model.Asset.BTC))
      .unfilled(amountOf("0", com.cryptoswap.venue.api.model.Asset.BTC))
      .tradableRemainder(amountOf("0", com.cryptoswap.venue.api.model.Asset.BTC))
      .proceeds(amountOf("8.1234", com.cryptoswap.venue.api.model.Asset.ETH))
      .venueFee(amountOf("0.0081234", com.cryptoswap.venue.api.model.Asset.ETH))
      .build());
    helper.publishPosted(postingWith(created, venueOrderPostingReference(created.exchangeId(), 1)));
    withdrawTopic.await(keyedBy(created), 1, PATIENCE);
    return created;
  }

  private ExchangeResponse payoutFailed() {
    var created = payoutRequested();
    helper.publishWithdrawalResult(failedWithdrawal(created.exchangeId(), "8.07470021"));
    awaitDelayed(created);
    return created;
  }

  private List<PlaceVenueOrderCommand> ordersOf(ExchangeResponse created, int count) {
    return orderTopic.await(keyedBy(created), count, PATIENCE).stream()
      .map(record -> objectMapper.readValue(record.value(), PlaceVenueOrderCommand.class))
      .toList();
  }

  private void awaitDelayed(ExchangeResponse created) {
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(exchangeServiceClient.exchange(created.exchangeId())
      .delayed()).isTrue());
  }

  private HttpResponse<String> order(ExchangeResponse created, String key, RecoveryAction action)
    throws IOException, InterruptedException {
    var path = OpsRoutes.EXCHANGE_RECOVERY.replace("{exchangeId}", created.exchangeId().toString());
    return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key)
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new RecoveryOrderRequest(action, REASON))))
      .build(), HttpResponse.BodyHandlers.ofString());
  }

  private List<JsonNode> actionsOn(ExchangeResponse created) throws IOException, InterruptedException {
    var uri = URI.create(serviceUrl + OpsRoutes.OPERATOR_ACTIONS + "?subjectType=" + SubjectType.EXCHANGE.name()
      + "&subject=" + created.exchangeId());
    var response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(uri)
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .GET().build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    var actions = objectMapper.readTree(response.body()).get("content");
    return List.copyOf(actions.valueStream().toList());
  }

  private void awaitRefund(ExchangeResponse created, ExchangeStatus status, RefundResponse refund) {
    await().atMost(PATIENCE).untilAsserted(() -> {
      var answer = exchangeServiceClient.exchange(created.exchangeId());
      assertThat(answer).extracting(ExchangeResponse::status, ExchangeResponse::failedReason,
        ExchangeResponse::refund).containsExactly(status, FailedReason.EXCHANGE_FAILED, refund);
    });
  }

  private List<WithdrawCommand> withdrawalsOf(ExchangeResponse created, int count) {
    return withdrawTopic.await(keyedBy(created), count, PATIENCE).stream()
      .map(record -> objectMapper.readValue(record.value(), WithdrawCommand.class))
      .toList();
  }

  private PostingRequestedEvent postingWith(ExchangeResponse created, String reference) {
    return postingTopic.await(postingOf(created, reference), 1, PATIENCE).stream()
      .map(record -> objectMapper.readValue(record.value(), PostingRequestedEvent.class))
      .findFirst()
      .orElseThrow();
  }

  private Predicate<ConsumerRecord<String, String>> postingOf(ExchangeResponse created, String reference) {
    return record -> keyedBy(created).test(record)
      && objectMapper.readValue(record.value(), PostingRequestedEvent.class).reference().equals(reference);
  }

  private static String returnReference(ExchangeResponse created) {
    return created.exchangeId() + ":VENUE_RETURN_TRIGGERED";
  }

  private static WithdrawalSettledEvent withdrawn(ExchangeResponse created, String reference,
    CryptoAmountResponse amount, String address, String hash, CryptoAmountResponse fee) {
    return new WithdrawalSettledEvent(UUID.randomUUID(), created.exchangeId(), reference, amount, address,
      WithdrawalOutcome.COMPLETED, "b6ae22b3aa844210a7041aee7589627c", hash, fee, null, Instant.now());
  }

  private static CryptoAmountResponse eth(String value) {
    return new CryptoAmountResponse(value, com.cryptoswap.venue.api.model.Asset.ETH);
  }

  private static CryptoAmountResponse venueBtc(String value) {
    return new CryptoAmountResponse(value, com.cryptoswap.venue.api.model.Asset.BTC);
  }

  private static com.cryptoswap.exchange.api.model.CryptoAmountResponse btc(String value) {
    return new com.cryptoswap.exchange.api.model.CryptoAmountResponse(value,
      com.cryptoswap.exchange.api.model.Asset.BTC);
  }
}
