package com.cryptoswap.exchange;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.completed;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.transferSettled;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.common.ExtraDepositBusinessTestHelper.depositOf;
import static com.cryptoswap.exchange.common.ExtraDepositBusinessTestHelper.referenceOf;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueClientIp;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.completedWithdrawal;
import static com.cryptoswap.exchange.test.fixtures.PayoutFixtures.payoutPostingReference;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExchangeTopics;
import com.cryptoswap.exchange.api.model.ExtraDepositCloseRequest;
import com.cryptoswap.exchange.api.model.ExtraDepositRetryRequest;
import com.cryptoswap.exchange.api.model.ExtraDepositReturnRequest;
import com.cryptoswap.exchange.api.model.ExtraDepositStatus;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.api.model.VerifyingReason;
import com.cryptoswap.exchange.api.model.WriteOffOrderRequest;
import com.cryptoswap.exchange.api.model.WriteOffResponse;
import com.cryptoswap.exchange.api.model.WriteOffStatus;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.ExtraDepositBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.Asset;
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
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = {
  "application.exchange.deposit-window=PT5S",
  "application.exchange.late-deposit-window=PT3S",
  "application.exchange.deposit-address-cooldown=PT15S"})
class ExtraDepositBusinessTest extends BusinessTest {

  private static final Duration PATIENCE = Duration.ofSeconds(60);
  private static final Duration LATE_DEPOSIT_WINDOW = Duration.ofSeconds(3);
  private static final Duration COOLDOWN = Duration.ofSeconds(15);
  private static final String RETURN_ADDRESS = "0x52908400098527886E0F7030069857D2E4169EE7";
  private static final String BTC_RETURN_ADDRESS = "bc1qextra0business0test0return0z7y6x5w4v3";
  private static final String REASON = "Guest asked for it back";

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;
  private final HttpClient http = HttpClient.newHttpClient();

  private KafkaTestProducer otherServices;
  private KafkaTestTopic releaseTopic;
  private KafkaTestTopic statusTopic;
  private ExchangeBusinessTestHelper helper;
  private ExtraDepositBusinessTestHelper extra;

  @Autowired
  ExtraDepositBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
    Environment environment, EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
  }

  @BeforeEach
  void openTopics() {
    otherServices = new KafkaTestProducer(context.kafkaBrokers());
    releaseTopic = new KafkaTestTopic(context.kafkaBrokers(), CustodyTopics.DEPOSIT_ADDRESS_RELEASES);
    statusTopic = new KafkaTestTopic(context.kafkaBrokers(), ExchangeTopics.STATUS_NOTIFICATIONS);
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context,
      otherServices);
    extra = new ExtraDepositBusinessTestHelper(context, objectMapper, helper);
  }

  @AfterEach
  void closeTopics() {
    extra.close();
    statusTopic.close();
    releaseTopic.close();
    otherServices.close();
  }

  @Test
  void shouldPostHoldTheAddressReturnAndPostAnotherAssetSentToAnExpiredExchangeThenReleaseTheAddress()
    throws Exception {
    // given
    givenEveryCheckPasses();
    var created = expired();
    var transferId = "transfer-extra-" + UUID.randomUUID();
    helper.publishDeposit(depositOf(created, transferId, AssetCode.ETH, "0.2", 30));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "DEPOSIT:1")));
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()),
      read -> read.status() == ExchangeStatus.VERIFYING && read.ownStatus() == ExchangeStatus.EXPIRED
        && read.verifyingReason() == VerifyingReason.IRREGULAR_DEPOSIT);
    var pastTheCooldown = created.depositDeadline().plus(LATE_DEPOSIT_WINDOW).plus(COOLDOWN).plusSeconds(3);
    await().atMost(PATIENCE).until(() -> Instant.now().isAfter(pastTheCooldown));
    assertThat(releaseTopic.readFor(keyedBy(created), Duration.ofSeconds(3))).isEmpty();
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, RETURN_ADDRESS, true, null, null));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH, RETURN_ADDRESS,
      Decision.PROCEED);
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.ETH, AssetCode.ETH, new BigDecimal("0.001")));

    // when
    orderReturn(created);
    var request = extra.transferRequest(created, referenceOf(created, transferId, "RETURN:1"));
    helper.publishTransferResult(completed(request, "0xreturn", new BigDecimal("0.0004"), AssetCode.ETH));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "RETURNED:1")));

    // then
    assertThat(request.amount()).isEqualByComparingTo("0.199");
    assertThat(request.destinationAddress()).isEqualTo(RETURN_ADDRESS);
    assertThat(releaseTopic.await(keyedBy(created), 1, PATIENCE)).hasSize(1);
    var read = exchangeServiceClient.exchange(created.exchangeId());
    assertThat(read.status()).isEqualTo(ExchangeStatus.EXPIRED);
    assertThat(read.ownStatus()).isNull();
  }

  @Test
  void shouldWriteOffAReturnedDepositThatIsThenDroppedOnceAnOperatorApprovesIt() throws Exception {
    // given
    givenEveryCheckPasses();
    var created = expired();
    var transferId = "transfer-extra-returned-" + UUID.randomUUID();
    helper.publishDeposit(depositOf(created, transferId, AssetCode.ETH, "0.2", 30));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "DEPOSIT:1")));
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().status(),
      status -> status == ExtraDepositStatus.DEPOSIT_POSTING_COMPLETED);
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, RETURN_ADDRESS, true, null, null));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH, RETURN_ADDRESS,
      Decision.PROCEED);
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.ETH, AssetCode.ETH, new BigDecimal("0.001")));
    orderReturn(created);
    var request = extra.transferRequest(created, referenceOf(created, transferId, "RETURN:1"));
    helper.publishTransferResult(completed(request, "0xreturn", new BigDecimal("0.0004"), AssetCode.ETH));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "RETURNED:1")));
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().status(),
      status -> status == ExtraDepositStatus.RETURN_POSTING_COMPLETED);
    var origin = referenceOf(created, transferId, "DROPPED");
    otherServices.send(CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS, created.exchangeId().toString(),
      objectMapper.writeValueAsString(new DepositDroppedNotification(created.exchangeId(), created.depositAddress(),
        transferId, "0xextra", AssetCode.ETH, new BigDecimal("0.2"), Instant.now())));
    var pending = await().atMost(PATIENCE).until(() -> writeOffOf(origin), Optional::isPresent).orElseThrow();
    var postedBeforeApproval = extra.postingsNamed(created, pending.id().toString(), Duration.ofSeconds(3));

    // when
    approve(pending.id());

    // then
    assertThat(pending.status()).isEqualTo(WriteOffStatus.PENDING);
    assertThat(postedBeforeApproval).isEmpty();
    var posting = extra.posting(created, pending.id() + ":WRITE_OFF_POSTING_TRIGGERED");
    assertThat(posting.entries()).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(List.of(debit(Account.LOSSES, Asset.ETH, "0.2"), credit(Account.CUSTODY, Asset.ETH, "0.2")));
    helper.publishPosted(posting);
    await().atMost(PATIENCE).until(() -> writeOffOf(origin).orElseThrow().status(),
      status -> status == WriteOffStatus.POSTING_COMPLETED);
    assertThat(ops(created).extraDeposits().getFirst().status()).isEqualTo(ExtraDepositStatus.RETURN_POSTING_COMPLETED);
  }

  @Test
  void shouldRefuseAReturnToADestinationScreeningRefusesAndKeepTheDeposit() throws Exception {
    // given
    givenEveryCheckPasses();
    var created = expired();
    var transferId = "transfer-extra-" + UUID.randomUUID();
    helper.publishDeposit(depositOf(created, transferId, AssetCode.ETH, "0.2", 30));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "DEPOSIT:1")));
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()),
      read -> read.status() == ExchangeStatus.VERIFYING && read.verifyingReason() == VerifyingReason.IRREGULAR_DEPOSIT);
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, RETURN_ADDRESS, true, null, null));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH, RETURN_ADDRESS,
      Decision.REFUSE);
    var before = ops(created).extraDeposits().getFirst();

    // when
    var refused = sendReturn(created, RETURN_ADDRESS);

    // then
    assertThat(refused.statusCode()).as(refused.body()).isEqualTo(400);
    assertThat(objectMapper.readValue(refused.body(), ApiError.class).code()).isEqualTo("CSW-EXC-0049");
    assertThat(ops(created).extraDeposits().getFirst()).usingRecursiveComparison().isEqualTo(before);
    assertThat(exchangeServiceClient.exchange(created.exchangeId()).status()).isEqualTo(ExchangeStatus.VERIFYING);
    assertThat(extra.transferRequestsWithin(created, Duration.ofSeconds(2))).isZero();
    assertThat(actionsOn(created)).extracting(OperatorActionResponse::action)
      .containsExactly(OperatorActionType.RETURN_DESTINATION_REFUSED);
  }

  @Test
  void shouldForgetAnotherAssetDroppedWhileConfirmingWithNoPosting() {
    // given
    givenEveryCheckPasses();
    var created = expired();
    var transferId = "transfer-extra-dropped-" + UUID.randomUUID();
    helper.publishDeposit(depositOf(created, transferId, AssetCode.ETH, "0.2", 0));
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()).status(),
      status -> status == ExchangeStatus.VERIFYING);

    // when
    otherServices.send(CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS, created.exchangeId().toString(),
      objectMapper.writeValueAsString(new DepositDroppedNotification(created.exchangeId(), created.depositAddress(),
        transferId, "0xextra", AssetCode.ETH, new BigDecimal("0.2"), Instant.now())));

    // then
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()).status(),
      status -> status == ExchangeStatus.EXPIRED);
    assertThat(extra.postingsNamed(created, referenceOf(created, transferId, ""), Duration.ofSeconds(3))).isEmpty();
  }

  @Test
  void shouldHoldAFinishedExchangeInVerifyingForASecondDepositAndPublishFinishedOnceItIsReturned()
    throws Exception {
    // given
    givenEveryCheckPasses();
    givenTheVenueGivesItsFundingAddress();
    var created = extra.payoutRequested();
    var transferId = "transfer-extra-same-" + UUID.randomUUID();
    helper.publishDeposit(depositOf(created, transferId, AssetCode.BTC, "0.01", 30));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "DEPOSIT:1")));

    // when
    helper.publishWithdrawalResult(completedWithdrawal(created.exchangeId(), "8.07470021", "0.0004"));
    helper.publishPosted(extra.posting(created, payoutPostingReference(created.exchangeId())));

    // then
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()),
      read -> read.status() == ExchangeStatus.VERIFYING && read.ownStatus() == ExchangeStatus.FINISHED);
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.BTC, BTC_RETURN_ADDRESS, true, null,
      null));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.BTC, BTC_RETURN_ADDRESS,
      Decision.PROCEED);
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    orderReturn(created, BTC_RETURN_ADDRESS);
    var request = extra.transferRequest(created, referenceOf(created, transferId, "RETURN:1"));
    helper.publishTransferResult(completed(request, "0xreturnbtc", new BigDecimal("0.00005"), AssetCode.BTC));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "RETURNED:1")));
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()).status(),
      status -> status == ExchangeStatus.FINISHED);
    assertThat(request.amount()).isEqualByComparingTo("0.0099");
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), Duration.ofSeconds(3))))
      .filteredOn(change -> change.status() == ExchangeStatus.FINISHED)
      .hasSize(1);
  }

  @Test
  void shouldScreenRefundLessTheFeeAndReleaseAfterTheRestartedCooldownADepositToAnExpiredExchange() {
    // given
    givenEveryCheckPasses();
    var created = expired();
    var oldEnd = created.depositDeadline().plus(LATE_DEPOSIT_WINDOW).plus(COOLDOWN);
    var cooling = created.depositDeadline().plus(LATE_DEPOSIT_WINDOW).plusSeconds(1);
    await().atMost(PATIENCE).until(() -> Instant.now().isAfter(cooling));
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    var transferId = "transfer-cooldown-" + UUID.randomUUID();

    // when
    helper.publishDeposit(depositOf(created, transferId, AssetCode.BTC, "0.01", 30));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "DEPOSIT:1")));
    var screening = extra.screeningRequest(created, referenceOf(created, transferId, "SCREENING:1"));
    helper.publishDecision(created, screening.reference(), Decision.PROCEED);
    var addressScreening = extra.addressScreeningRequest(created, referenceOf(created, transferId, "ADDRESS:1"));
    var sentBeforeTheProceed = extra.transferRequestsWithin(created, Duration.ofSeconds(2));
    extra.publishExtraDepositRefundCleared(created, transferId);
    var request = extra.transferRequest(created, referenceOf(created, transferId, "RETURN:1"));
    helper.publishTransferResult(completed(request, "0xrefund", new BigDecimal("0.00005"), AssetCode.BTC));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "RETURNED:1")));
    var settled = Instant.now();

    // then
    assertThat(settled).as("the refund settles inside the first cooldown").isBefore(oldEnd);
    assertThat(screening.amount()).isEqualByComparingTo("0.01");
    assertThat(addressScreening.address()).isEqualTo(SOME_REFUND_ADDRESS);
    assertThat(sentBeforeTheProceed).isZero();
    assertThat(request.amount()).isEqualByComparingTo("0.0099");
    assertThat(request.destinationAddress()).isEqualTo(SOME_REFUND_ADDRESS);
    assertThat(exchangeServiceClient.exchange(created.exchangeId()).status()).isEqualTo(ExchangeStatus.EXPIRED);
    assertThat(releaseTopic.readFor(keyedBy(created), Duration.between(Instant.now(), oldEnd.plusSeconds(3))))
      .isEmpty();
    assertThat(releaseTopic.await(keyedBy(created), 1, PATIENCE)).hasSize(1);
    assertThat(Instant.now()).isAfter(settled.plus(COOLDOWN).minusSeconds(1));
    assertThat(exchangeServiceClient.exchange(created.exchangeId()).status()).isEqualTo(ExchangeStatus.EXPIRED);
  }

  @Test
  void shouldReverseAnotherAssetDroppedWhileItsFeePostingIsRefusedOnceTheRetriedFeeIsPosted() throws Exception {
    // given
    givenEveryCheckPasses();
    var created = expired();
    var transferId = "transfer-extra-fee-" + UUID.randomUUID();
    helper.publishDeposit(depositOf(created, transferId, AssetCode.ETH, "0.2", 30));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "DEPOSIT:1")));
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().status(),
      status -> status == ExtraDepositStatus.DEPOSIT_POSTING_COMPLETED);
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.ETH, RETURN_ADDRESS, true, null, null));
    complianceService.stubScreeningForAnyExchange(com.cryptoswap.compliance.api.model.Asset.ETH, RETURN_ADDRESS,
      Decision.PROCEED);
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.ETH, AssetCode.ETH, new BigDecimal("0.001")));
    orderReturn(created);
    var request = extra.transferRequest(created, referenceOf(created, transferId, "RETURN:1"));
    helper.publishTransferResult(transferSettled(request, TransferOutcome.FAILED, null, new BigDecimal("0.0004"),
      AssetCode.ETH, "The custody vendor refused the send", Instant.now()));
    helper.publishRefused(extra.posting(created, referenceOf(created, transferId, "FEE:1")));
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().status(),
      status -> status == ExtraDepositStatus.RETURN_FEE_POSTING_FAILED);
    otherServices.send(CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS, created.exchangeId().toString(),
      objectMapper.writeValueAsString(new DepositDroppedNotification(created.exchangeId(), created.depositAddress(),
        transferId, "0xextra", AssetCode.ETH, new BigDecimal("0.2"), Instant.now())));
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().droppedAt() != null);

    // when
    retry(created);
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "FEE:2")));
    var reversal = extra.posting(created, referenceOf(created, transferId, "DROPPED:1"));
    helper.publishPosted(reversal);

    // then
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().status(),
      status -> status == ExtraDepositStatus.DROP_POSTING_COMPLETED);
    assertThat(reversal.entries()).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(List.of(debit(Account.OWED_TO_GUESTS, Asset.ETH, "0.2"), credit(Account.CUSTODY, Asset.ETH, "0.2")));
  }

  @Test
  void shouldReverseAnotherAssetAnOperatorClosedOnceItIsDroppedAfterARetryWithTheStatusUnchanged() throws Exception {
    // given
    givenEveryCheckPasses();
    var created = expired();
    var transferId = "transfer-extra-closed-" + UUID.randomUUID();
    helper.publishDeposit(depositOf(created, transferId, AssetCode.ETH, "0.2", 30));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "DEPOSIT:1")));
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().status(),
      status -> status == ExtraDepositStatus.DEPOSIT_POSTING_COMPLETED);
    close(created);
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().status(),
      status -> status == ExtraDepositStatus.CLOSED);

    // when
    otherServices.send(CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS, created.exchangeId().toString(),
      objectMapper.writeValueAsString(new DepositDroppedNotification(created.exchangeId(), created.depositAddress(),
        transferId, "0xextra", AssetCode.ETH, new BigDecimal("0.2"), Instant.now())));
    var first = extra.posting(created, referenceOf(created, transferId, "DROPPED:1"));
    helper.publishRefused(first);
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().status(),
      status -> status == ExtraDepositStatus.DROP_POSTING_FAILED);
    retry(created);
    var reversal = extra.posting(created, referenceOf(created, transferId, "DROPPED:2"));
    helper.publishPosted(reversal);

    // then
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().status(),
      status -> status == ExtraDepositStatus.DROP_POSTING_COMPLETED);
    var record = ops(created).extraDeposits().getFirst();
    assertThat(List.of(record.closed(), record.droppedAt() != null, record.open())).isEqualTo(List.of(true, true,
      false));
    assertThat(List.of(first.entries(), reversal.entries())).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(List.of(
        List.of(debit(Account.OWED_TO_GUESTS, Asset.ETH, "0.2"), credit(Account.CUSTODY, Asset.ETH, "0.2")),
        List.of(debit(Account.OWED_TO_GUESTS, Asset.ETH, "0.2"), credit(Account.CUSTODY, Asset.ETH, "0.2"))));
    assertThat(exchangeServiceClient.exchange(created.exchangeId()).status()).isEqualTo(ExchangeStatus.EXPIRED);
    assertThat(releaseTopic.readFor(keyedBy(created), Duration.ofSeconds(3))).hasSizeLessThanOrEqualTo(1);
    assertThat(helper.statusChanges(statusTopic.readFor(keyedBy(created), Duration.ofSeconds(3))))
      .filteredOn(change -> change.status() == ExchangeStatus.VERIFYING)
      .hasSize(1);
  }

  @Test
  void shouldReleaseTheAddressWhenAnOperatorClosesAConfirmingDepositThenPostItOnceItConfirmsLate()
    throws Exception {
    // given
    givenEveryCheckPasses();
    var created = expired();
    var transferId = "transfer-extra-late-" + UUID.randomUUID();
    heldWhileConfirming(created, transferId);
    close(created);
    assertThat(releaseTopic.await(keyedBy(created), 1, PATIENCE)).hasSize(1);
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()).status(),
      status -> status == ExchangeStatus.EXPIRED);

    // when
    helper.publishDeposit(depositOf(created, transferId, AssetCode.ETH, "0.2", 30));
    var posting = extra.posting(created, referenceOf(created, transferId, "DEPOSIT:1"));
    helper.publishPosted(posting);

    // then
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().status(),
      status -> status == ExtraDepositStatus.DEPOSIT_POSTING_COMPLETED);
    var record = ops(created).extraDeposits().getFirst();
    assertThat(List.of(record.closed(), record.open())).isEqualTo(List.of(true, false));
    assertThat(posting.entries()).usingRecursiveComparison()
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(List.of(debit(Account.CUSTODY, Asset.ETH, "0.2"), credit(Account.OWED_TO_GUESTS, Asset.ETH, "0.2")));
    assertThat(extra.postingsNamed(created, referenceOf(created, transferId, "DEPOSIT:1"), Duration.ofSeconds(3)))
      .hasSize(1);
    assertThat(releaseTopic.readFor(keyedBy(created), Duration.ofSeconds(3))).hasSize(1);
    assertThat(exchangeServiceClient.exchange(created.exchangeId()).status()).isEqualTo(ExchangeStatus.EXPIRED);
  }

  @Test
  void shouldRecordTheDropOfADepositAnOperatorClosedWhileConfirmingWithNoPosting() throws Exception {
    // given
    givenEveryCheckPasses();
    var created = expired();
    var transferId = "transfer-extra-closed-dropped-" + UUID.randomUUID();
    heldWhileConfirming(created, transferId);
    close(created);
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().status(),
      status -> status == ExtraDepositStatus.CLOSED);

    // when
    otherServices.send(CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS, created.exchangeId().toString(),
      objectMapper.writeValueAsString(new DepositDroppedNotification(created.exchangeId(), created.depositAddress(),
        transferId, "0xextra", AssetCode.ETH, new BigDecimal("0.2"), Instant.now())));

    // then
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().status(),
      status -> status == ExtraDepositStatus.DROPPED);
    assertThat(extra.postingsNamed(created, referenceOf(created, transferId, ""), Duration.ofSeconds(3))).isEmpty();
    assertThat(exchangeServiceClient.exchange(created.exchangeId()).status()).isEqualTo(ExchangeStatus.EXPIRED);
  }

  @Test
  void shouldStopTheRefundOfADepositToAnExpiredExchangeWhenScreeningRefusesTheRefundAddress() throws Exception {
    // given
    givenEveryCheckPasses();
    var created = expired();
    var cooling = created.depositDeadline().plus(LATE_DEPOSIT_WINDOW).plusSeconds(1);
    await().atMost(PATIENCE).until(() -> Instant.now().isAfter(cooling));
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    var transferId = "transfer-refused-" + UUID.randomUUID();
    helper.publishDeposit(depositOf(created, transferId, AssetCode.BTC, "0.01", 30));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "DEPOSIT:1")));
    var screening = extra.screeningRequest(created, referenceOf(created, transferId, "SCREENING:1"));
    helper.publishDecision(created, screening.reference(), Decision.PROCEED);

    // when
    extra.publishExtraDepositRefundDecision(created, transferId, 1, Decision.REFUSE);

    // then
    await().atMost(PATIENCE).until(() -> ops(created).extraDeposits().getFirst().status(),
      status -> status == ExtraDepositStatus.REFUND_SCREENING_FAILED);
    assertThat(extra.transferRequestsWithin(created, Duration.ofSeconds(2))).isZero();
    assertThat(ops(created).extraDeposits().getFirst().retryOffered()).isTrue();
  }

  private void heldWhileConfirming(ExchangeResponse created, String transferId) {
    helper.publishDeposit(depositOf(created, transferId, AssetCode.ETH, "0.2", 0));
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()).status(),
      status -> status == ExchangeStatus.VERIFYING);
    var pastTheCooldown = created.depositDeadline().plus(LATE_DEPOSIT_WINDOW).plus(COOLDOWN).plusSeconds(3);
    await().atMost(PATIENCE).until(() -> Instant.now().isAfter(pastTheCooldown));
    assertThat(releaseTopic.readFor(keyedBy(created), Duration.ofSeconds(3))).isEmpty();
  }

  private ExchangeResponse expired() {
    var created = exchangeServiceClient.createExchange(UUID.randomUUID().toString(), uniqueClientIp(),
      CREATE_EXCHANGE_REQUEST);
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()).status(),
      status -> status == ExchangeStatus.EXPIRED);
    return created;
  }

  private void orderReturn(ExchangeResponse created) throws IOException, InterruptedException {
    orderReturn(created, RETURN_ADDRESS);
  }

  private void orderReturn(ExchangeResponse created, String destination) throws IOException,
    InterruptedException {
    var response = sendReturn(created, destination);
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
  }

  private List<OperatorActionResponse> actionsOn(ExchangeResponse created) throws IOException,
    InterruptedException {
    var uri = URI.create(serviceUrl + OpsRoutes.OPERATOR_ACTIONS + "?subjectType=" + SubjectType.EXCHANGE.name()
      + "&subject=" + created.exchangeId());
    var response = http.send(HttpRequest.newBuilder(uri)
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .GET().build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), ActionPage.class).content();
  }

  private record ActionPage(List<OperatorActionResponse> content) {
  }

  private HttpResponse<String> sendReturn(ExchangeResponse created, String destination) throws IOException,
    InterruptedException {
    var depositId = ops(created).extraDeposits().getFirst().extraDepositId();
    var path = OpsRoutes.RETURN_EXTRA_DEPOSIT.replace("{exchangeId}", created.exchangeId().toString())
      .replace("{depositId}", depositId.toString());
    return http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, depositId.toString())
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new ExtraDepositReturnRequest(destination, REASON))))
      .build(), HttpResponse.BodyHandlers.ofString());
  }

  private void close(ExchangeResponse created) throws IOException, InterruptedException {
    var depositId = ops(created).extraDeposits().getFirst().extraDepositId();
    var path = OpsRoutes.CLOSE_EXTRA_DEPOSIT.replace("{exchangeId}", created.exchangeId().toString())
      .replace("{depositId}", depositId.toString());
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, UUID.randomUUID().toString())
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new ExtraDepositCloseRequest(REASON))))
      .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
  }

  private void retry(ExchangeResponse created) throws IOException, InterruptedException {
    var depositId = ops(created).extraDeposits().getFirst().extraDepositId();
    var path = OpsRoutes.RETRY_EXTRA_DEPOSIT.replace("{exchangeId}", created.exchangeId().toString())
      .replace("{depositId}", depositId.toString());
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, UUID.randomUUID().toString())
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new ExtraDepositRetryRequest(REASON))))
      .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
  }

  private OpsExchangeResponse ops(ExchangeResponse created) throws IOException, InterruptedException {
    var path = OpsRoutes.EXCHANGE.replace("{exchangeId}", created.exchangeId().toString());
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .GET().build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), OpsExchangeResponse.class);
  }

  private Optional<WriteOffResponse> writeOffOf(String origin) throws IOException, InterruptedException {
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + OpsRoutes.WRITE_OFFS + "?size=100"))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .GET().build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), WriteOffPage.class).content().stream()
      .filter(writeOff -> writeOff.origin().equals(origin)).findFirst();
  }

  private record WriteOffPage(List<WriteOffResponse> content) {
  }

  private void approve(UUID writeOffId) throws IOException, InterruptedException {
    var path = OpsRoutes.APPROVE_WRITE_OFF.replace("{writeOffId}", writeOffId.toString());
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, UUID.randomUUID().toString())
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new WriteOffOrderRequest("Checked against custody"))))
      .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
  }
}
