package com.cryptoswap.exchange;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.transferSettled;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.unassignedDepositNotification;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.test.RestControllerAbstractTest.apiError;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.UnassignedDepositFixtures.RETRY_REASON;
import static com.cryptoswap.ledger.api.model.PostingFixtures.credit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.debit;
import static com.cryptoswap.ledger.api.model.PostingFixtures.posted;
import static com.cryptoswap.ledger.api.model.PostingFixtures.refused;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AddressValidationResponse;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.DepositDroppedNotification;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.RequestTransferCommand;
import com.cryptoswap.custody.api.model.TransferOutcome;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.DepositReturnResponse;
import com.cryptoswap.exchange.api.model.OperatorActionResponse;
import com.cryptoswap.exchange.api.model.OperatorActionType;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.RetryUnassignedPostingRequest;
import com.cryptoswap.exchange.api.model.ReturnUnassignedDepositRequest;
import com.cryptoswap.exchange.api.model.SubjectType;
import com.cryptoswap.exchange.api.model.UnassignedDepositResponse;
import com.cryptoswap.exchange.api.model.UnassignedDepositStatus;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.application.controller.ErrorCodes;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.domain.unassigneddeposit.model.core.UnassignedDeposit;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
import com.cryptoswap.ledger.api.model.Account;
import com.cryptoswap.ledger.api.model.Asset;
import com.cryptoswap.ledger.api.model.PostingRequestedEvent;
import com.cryptoswap.ledger.api.model.RefusalReason;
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
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

class UnassignedDepositBusinessTest extends BusinessTest {

  private static final String DEPOSIT_ADDRESS = "bc1qunassigned0business0test0address0q8x7k2";
  private static final String TRANSFER_ID = "transfer-unassigned-business-" + UUID.randomUUID();
  private static final String DROPPED_ADDRESS = "bc1qunassigned0business0test0dropped0q8x7k3";
  private static final String DROPPED_TRANSFER_ID = "transfer-unassigned-dropped-" + UUID.randomUUID();
  private static final String DEPOSIT_HASH = "9a8b7c6d5e4f3a2b1c0d9e8f7a6b5c4d3e2f1a0b9c8d7e6f5a4b3c2d1e0f9a8b";
  private static final String RETURN_ADDRESS = "bc1qsender0business0test0return0z7y6x5w4v3";
  private static final String RETURN_HASH = "1f2e3d4c5b6a7980f1e2d3c4b5a69788f1e2d3c4b5a69788f1e2d3c4b5a69788";
  private static final String REASON = "Sender asked for it back";
  private static final Instant SOME_TIME = Instant.parse("2026-12-03T09:00:00Z");
  private static final String KEY = UnassignedDeposit.keyOf(TRANSFER_ID, DEPOSIT_ADDRESS);
  private static final String DROPPED_KEY = UnassignedDeposit.keyOf(DROPPED_TRANSFER_ID, DROPPED_ADDRESS);
  private static final String RETRIED_ADDRESS = "bc1qunassigned0business0test0retried0q8x7k4";
  private static final String RETRIED_TRANSFER_ID = "transfer-unassigned-retried-" + UUID.randomUUID();
  private static final String RETRIED_KEY = UnassignedDeposit.keyOf(RETRIED_TRANSFER_ID, RETRIED_ADDRESS);
  private static final String RETURN_RETRIED_ADDRESS = "bc1qunassigned0business0test0return0retried0q8x7k5";
  private static final String RETURN_RETRIED_TRANSFER_ID = "transfer-unassigned-return-retried-" + UUID.randomUUID();
  private static final String RETURN_RETRIED_KEY = UnassignedDeposit.keyOf(RETURN_RETRIED_TRANSFER_ID,
    RETURN_RETRIED_ADDRESS);
  private static final String DROP_RETRIED_ADDRESS = "bc1qunassigned0business0test0drop0retried0q8x7k7";
  private static final String DROP_RETRIED_TRANSFER_ID = "transfer-unassigned-drop-retried-" + UUID.randomUUID();
  private static final String DROP_RETRIED_KEY = UnassignedDeposit.keyOf(DROP_RETRIED_TRANSFER_ID,
    DROP_RETRIED_ADDRESS);
  private static final String FEE_RETRIED_ADDRESS = "bc1qunassigned0business0test0fee0retried0q8x7k8";
  private static final String FEE_RETRIED_TRANSFER_ID = "transfer-unassigned-fee-retried-" + UUID.randomUUID();
  private static final String FEE_RETRIED_KEY = UnassignedDeposit.keyOf(FEE_RETRIED_TRANSFER_ID,
    FEE_RETRIED_ADDRESS);
  private static final String FEE_DROPPED_ADDRESS = "bc1qunassigned0business0test0fee0dropped0q8x7k9";
  private static final String FEE_DROPPED_TRANSFER_ID = "transfer-unassigned-fee-dropped-" + UUID.randomUUID();
  private static final String FEE_DROPPED_KEY = UnassignedDeposit.keyOf(FEE_DROPPED_TRANSFER_ID,
    FEE_DROPPED_ADDRESS);
  private static final String NOT_RETRIED_ADDRESS = "bc1qunassigned0business0test0not0retried0q8x7k6";
  private static final String NOT_RETRIED_TRANSFER_ID = "transfer-unassigned-not-retried-" + UUID.randomUUID();
  private static final String NOT_RETRIED_KEY = UnassignedDeposit.keyOf(NOT_RETRIED_TRANSFER_ID,
    NOT_RETRIED_ADDRESS);

  private final ObjectMapper objectMapper;
  private final TestContext context;
  private final HttpClient http = HttpClient.newHttpClient();

  private KafkaTestProducer otherServices;
  private KafkaTestTopic postingRequests;
  private KafkaTestTopic transferRequests;

  private record ActionPage(List<OperatorActionResponse> content) {
  }

  private record Page(List<UnassignedDepositResponse> content) {
  }

  private record Refusal(int httpStatus, ApiError error) {
  }

  @Autowired
  UnassignedDepositBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, Environment environment,
    EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.context = TestContext.of(environment, routing);
  }

  @BeforeEach
  void openTopics() {
    otherServices = new KafkaTestProducer(context.kafkaBrokers());
    postingRequests = new KafkaTestTopic(context.kafkaBrokers(), context.postingRequests());
    transferRequests = new KafkaTestTopic(context.kafkaBrokers(), CustodyTopics.TRANSFER_REQUESTS);
  }

  @AfterEach
  void closeTopics() {
    transferRequests.close();
    postingRequests.close();
    otherServices.close();
  }

  @Test
  void shouldRecordReturnAndRecordTheReturnOfADepositNoExchangeHeld() throws Exception {
    // given
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.BTC, RETURN_ADDRESS, true, null, null));
    complianceService.stubScreeningForAnyUnassignedDeposit(com.cryptoswap.compliance.api.model.Asset.BTC,
      RETURN_ADDRESS,
      Decision.PROCEED);
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.00005")));

    // when
    publish(CustodyTopics.DEPOSIT_NOTIFICATIONS, unassignedDepositNotification(DEPOSIT_ADDRESS, TRANSFER_ID,
      DEPOSIT_HASH, 2, AssetCode.BTC, "0.01", SOME_TIME));
    var depositPosting = only(postingRequests.await(record -> DEPOSIT_ADDRESS.equals(record.key()), 1, PATIENCE),
      PostingRequestedEvent.class);
    publish(context.postingResults(), posted(depositPosting));
    var recorded = awaitStatus(UnassignedDepositStatus.DEPOSIT_POSTING_COMPLETED);

    var returned = requestReturn(recorded.id());
    var transfer = only(transferRequests.await(record -> DEPOSIT_ADDRESS.equals(record.key()), 1, PATIENCE),
      RequestTransferCommand.class);
    publish(CustodyTopics.TRANSFER_RESULTS, transferSettled(transfer, TransferOutcome.COMPLETED, RETURN_HASH,
      new BigDecimal("0.00004"), AssetCode.BTC, null, SOME_TIME));
    var postings = postingRequests.await(record -> DEPOSIT_ADDRESS.equals(record.key()), 2, PATIENCE);
    var returnPosting = objectMapper.readValue(postings.getLast().value(), PostingRequestedEvent.class);
    publish(context.postingResults(), posted(returnPosting));

    // then
    assertThat(returned.status()).isEqualTo(UnassignedDepositStatus.RETURN_TRIGGERED);
    assertThat(depositPosting).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, DEPOSIT_ADDRESS, KEY + ":DEPOSIT_POSTING_TRIGGERED",
        UnassignedDeposit.DEPOSIT_RECEIVED, List.of(
          debit(Account.CUSTODY, Asset.BTC, "0.01"),
          credit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.01"))));
    assertThat(transfer).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new RequestTransferCommand(KEY + ":RETURN_TRIGGERED:1", TransferPurpose.RETURN_DEPOSIT, null,
        AssetCode.BTC, new BigDecimal("0.00995"), RETURN_ADDRESS, TRANSFER_ID, DEPOSIT_ADDRESS));
    assertThat(returnPosting).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, DEPOSIT_ADDRESS, KEY + ":RETURN_POSTING_TRIGGERED:1",
        UnassignedDeposit.DEPOSIT_RETURNED, List.of(
          debit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.01"),
          credit(Account.CUSTODY, Asset.BTC, "0.00995"),
          credit(Account.NETWORK_FEES, Asset.BTC, "0.00005"),
          debit(Account.NETWORK_FEES, Asset.BTC, "0.00004"),
          credit(Account.CUSTODY, Asset.BTC, "0.00004"))));
    assertThat(awaitStatus(UnassignedDepositStatus.RETURN_POSTING_COMPLETED)).usingRecursiveComparison()
      .ignoringFields("firstSeenAt", "statusChangedAt")
      .isEqualTo(new UnassignedDepositResponse(recorded.id(), TRANSFER_ID, DEPOSIT_ADDRESS, DEPOSIT_HASH,
        btc("0.01"), 2, 2, UnassignedDepositStatus.RETURN_POSTING_COMPLETED, Instant.EPOCH, null, Instant.EPOCH,
        new DepositReturnResponse(1, RETURN_ADDRESS, REASON, ALICE, btc("0.00995"), btc("0.00005"), RETURN_HASH,
          btc("0.00004"), null)));
  }

  @Test
  void shouldRefuseAReturnToADestinationScreeningRefusesAndSendNothing() throws Exception {
    // given
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.BTC, RETURN_ADDRESS, true, null, null));
    complianceService.stubScreeningForAnyUnassignedDeposit(com.cryptoswap.compliance.api.model.Asset.BTC,
      RETURN_ADDRESS, Decision.REFUSE);
    publish(CustodyTopics.DEPOSIT_NOTIFICATIONS, unassignedDepositNotification(DEPOSIT_ADDRESS, TRANSFER_ID,
      DEPOSIT_HASH, 2, AssetCode.BTC, "0.01", SOME_TIME));
    var depositPosting = only(postingRequests.await(record -> DEPOSIT_ADDRESS.equals(record.key()), 1, PATIENCE),
      PostingRequestedEvent.class);
    publish(context.postingResults(), posted(depositPosting));
    var recorded = awaitStatus(UnassignedDepositStatus.DEPOSIT_POSTING_COMPLETED);

    // when
    var refused = sendReturn(recorded.id(), "business-return-refused");

    // then
    assertThat(refused.statusCode()).as(refused.body()).isEqualTo(400);
    assertThat(objectMapper.readValue(refused.body(), ApiError.class).code()).isEqualTo("CSW-EXC-0049");
    assertThat(awaitStatus(UnassignedDepositStatus.DEPOSIT_POSTING_COMPLETED).depositReturn()).isNull();
    assertThat(transferRequests.readFor(record -> DEPOSIT_ADDRESS.equals(record.key()), Duration.ofSeconds(2)))
      .isEmpty();
    assertThat(actionsOn(recorded.id())).extracting(OperatorActionResponse::action)
      .containsExactly(OperatorActionType.RETURN_DESTINATION_REFUSED);
  }

  @Test
  void shouldReverseTheRecordOfADepositDroppedAfterItsPosting() throws Exception {
    // given
    publish(CustodyTopics.DEPOSIT_NOTIFICATIONS, DROPPED_ADDRESS, unassignedDepositNotification(DROPPED_ADDRESS,
      DROPPED_TRANSFER_ID, DEPOSIT_HASH, 2, AssetCode.BTC, "0.01", SOME_TIME));
    var depositPosting = only(postingRequests.await(record -> DROPPED_ADDRESS.equals(record.key()), 1, PATIENCE),
      PostingRequestedEvent.class);
    publish(context.postingResults(), DROPPED_ADDRESS, posted(depositPosting));
    var recorded = awaitStatus(DROPPED_TRANSFER_ID, UnassignedDepositStatus.DEPOSIT_POSTING_COMPLETED);

    // when
    publish(CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS, DROPPED_ADDRESS, new DepositDroppedNotification(null,
      DROPPED_ADDRESS, DROPPED_TRANSFER_ID, DEPOSIT_HASH, AssetCode.BTC, new BigDecimal("0.01"), SOME_TIME));
    var postings = postingRequests.await(record -> DROPPED_ADDRESS.equals(record.key()), 2, PATIENCE);
    var mirror = objectMapper.readValue(postings.getLast().value(), PostingRequestedEvent.class);
    publish(context.postingResults(), DROPPED_ADDRESS, posted(mirror));

    // then
    assertThat(mirror).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, DROPPED_ADDRESS, DROPPED_KEY + ":DEPOSIT_DROPPED",
        UnassignedDeposit.DEPOSIT_DROPPED, List.of(
          debit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.01"),
          credit(Account.CUSTODY, Asset.BTC, "0.01"))));
    assertThat(awaitStatus(DROPPED_TRANSFER_ID, UnassignedDepositStatus.DROP_POSTING_COMPLETED))
      .usingRecursiveComparison().ignoringFields("firstSeenAt", "statusChangedAt")
      .withComparatorForFields(UnassignedDepositBusinessTest::bothRecorded, "droppedAt")
      .isEqualTo(new UnassignedDepositResponse(recorded.id(), DROPPED_TRANSFER_ID, DROPPED_ADDRESS, DEPOSIT_HASH,
        btc("0.01"), 2, 2, UnassignedDepositStatus.DROP_POSTING_COMPLETED, Instant.EPOCH, Instant.EPOCH,
        Instant.EPOCH, null));
  }

  @Test
  void shouldRetryARefusedDepositPostingToItsRecord() throws Exception {
    // given
    publish(CustodyTopics.DEPOSIT_NOTIFICATIONS, RETRIED_ADDRESS, unassignedDepositNotification(RETRIED_ADDRESS,
      RETRIED_TRANSFER_ID, DEPOSIT_HASH, 2, AssetCode.BTC, "0.01", SOME_TIME));
    var refused = posting(RETRIED_ADDRESS, RETRIED_KEY + ":DEPOSIT_POSTING_TRIGGERED");
    publish(context.postingResults(), RETRIED_ADDRESS, refused(refused, RefusalReason.UNBALANCED));
    var failed = awaitStatus(RETRIED_TRANSFER_ID, UnassignedDepositStatus.DEPOSIT_POSTING_FAILED);

    // when
    var retried = retryPosting(failed.id(), "business-retry-1");
    var retriedPosting = posting(RETRIED_ADDRESS, RETRIED_KEY + ":DEPOSIT_POSTING_TRIGGERED:2");
    publish(context.postingResults(), RETRIED_ADDRESS, posted(retriedPosting));

    // then
    assertThat(retried.statusCode()).as(retried.body()).isEqualTo(200);
    assertThat(retriedPosting).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, RETRIED_ADDRESS, RETRIED_KEY + ":DEPOSIT_POSTING_TRIGGERED:2",
        UnassignedDeposit.DEPOSIT_RECEIVED, List.of(
          debit(Account.CUSTODY, Asset.BTC, "0.01"),
          credit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.01"))));
    assertThat(awaitStatus(RETRIED_TRANSFER_ID, UnassignedDepositStatus.DEPOSIT_POSTING_COMPLETED).id())
      .isEqualTo(failed.id());
  }

  @Test
  void shouldRetryARefusedReturnPostingToItsRecord() throws Exception {
    // given
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.BTC, RETURN_ADDRESS, true, null, null));
    complianceService.stubScreeningForAnyUnassignedDeposit(com.cryptoswap.compliance.api.model.Asset.BTC,
      RETURN_ADDRESS,
      Decision.PROCEED);
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.00005")));
    publish(CustodyTopics.DEPOSIT_NOTIFICATIONS, RETURN_RETRIED_ADDRESS, unassignedDepositNotification(
      RETURN_RETRIED_ADDRESS, RETURN_RETRIED_TRANSFER_ID, DEPOSIT_HASH, 2, AssetCode.BTC, "0.01", SOME_TIME));
    publish(context.postingResults(), RETURN_RETRIED_ADDRESS,
      posted(posting(RETURN_RETRIED_ADDRESS, RETURN_RETRIED_KEY + ":DEPOSIT_POSTING_TRIGGERED")));
    var recorded = awaitStatus(RETURN_RETRIED_TRANSFER_ID, UnassignedDepositStatus.DEPOSIT_POSTING_COMPLETED);
    requestReturn(recorded.id());
    var transfer = only(transferRequests.await(record -> RETURN_RETRIED_ADDRESS.equals(record.key()), 1, PATIENCE),
      RequestTransferCommand.class);
    publish(CustodyTopics.TRANSFER_RESULTS, RETURN_RETRIED_ADDRESS, transferSettled(transfer,
      TransferOutcome.COMPLETED, RETURN_HASH, new BigDecimal("0.00004"), AssetCode.BTC, null, SOME_TIME));
    var refused = posting(RETURN_RETRIED_ADDRESS, RETURN_RETRIED_KEY + ":RETURN_POSTING_TRIGGERED:1");
    publish(context.postingResults(), RETURN_RETRIED_ADDRESS, refused(refused, RefusalReason.UNBALANCED));
    awaitStatus(RETURN_RETRIED_TRANSFER_ID, UnassignedDepositStatus.RETURN_POSTING_FAILED);

    // when
    var retried = retryPosting(recorded.id(), "business-retry-return");
    var retriedPosting = posting(RETURN_RETRIED_ADDRESS, RETURN_RETRIED_KEY + ":RETURN_POSTING_TRIGGERED:1:2");
    publish(context.postingResults(), RETURN_RETRIED_ADDRESS, posted(retriedPosting));

    // then
    assertThat(retried.statusCode()).as(retried.body()).isEqualTo(200);
    assertThat(retriedPosting).usingRecursiveComparison().ignoringFields("reference")
      .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(refused);
    assertThat(awaitStatus(RETURN_RETRIED_TRANSFER_ID, UnassignedDepositStatus.RETURN_POSTING_COMPLETED).id())
      .isEqualTo(recorded.id());
  }

  @Test
  void shouldRetryARefusedDropPostingToItsRecord() throws Exception {
    // given
    publish(CustodyTopics.DEPOSIT_NOTIFICATIONS, DROP_RETRIED_ADDRESS, unassignedDepositNotification(
      DROP_RETRIED_ADDRESS, DROP_RETRIED_TRANSFER_ID, DEPOSIT_HASH, 2, AssetCode.BTC, "0.01", SOME_TIME));
    publish(context.postingResults(), DROP_RETRIED_ADDRESS,
      posted(posting(DROP_RETRIED_ADDRESS, DROP_RETRIED_KEY + ":DEPOSIT_POSTING_TRIGGERED")));
    var recorded = awaitStatus(DROP_RETRIED_TRANSFER_ID, UnassignedDepositStatus.DEPOSIT_POSTING_COMPLETED);
    publish(CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS, DROP_RETRIED_ADDRESS, new DepositDroppedNotification(null,
      DROP_RETRIED_ADDRESS, DROP_RETRIED_TRANSFER_ID, DEPOSIT_HASH, AssetCode.BTC, new BigDecimal("0.01"),
      SOME_TIME));
    var refused = posting(DROP_RETRIED_ADDRESS, DROP_RETRIED_KEY + ":DEPOSIT_DROPPED");
    publish(context.postingResults(), DROP_RETRIED_ADDRESS, refused(refused, RefusalReason.UNBALANCED));
    awaitStatus(DROP_RETRIED_TRANSFER_ID, UnassignedDepositStatus.DROP_POSTING_FAILED);

    // when
    var retried = retryPosting(recorded.id(), "business-retry-drop");
    var retriedPosting = posting(DROP_RETRIED_ADDRESS, DROP_RETRIED_KEY + ":DEPOSIT_DROPPED:2");
    publish(context.postingResults(), DROP_RETRIED_ADDRESS, posted(retriedPosting));

    // then
    assertThat(retried.statusCode()).as(retried.body()).isEqualTo(200);
    assertThat(retriedPosting).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, DROP_RETRIED_ADDRESS, DROP_RETRIED_KEY + ":DEPOSIT_DROPPED:2",
        UnassignedDeposit.DEPOSIT_DROPPED, List.of(
          debit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.01"),
          credit(Account.CUSTODY, Asset.BTC, "0.01"))));
    assertThat(awaitStatus(DROP_RETRIED_TRANSFER_ID, UnassignedDepositStatus.DROP_POSTING_COMPLETED).id())
      .isEqualTo(recorded.id());
    assertThat(actionsOn(recorded.id())).singleElement().usingRecursiveComparison()
      .ignoringFields("id", "actedAt")
      .isEqualTo(new OperatorActionResponse(null, ALICE, OperatorActionType.RETRY_UNASSIGNED_POSTING,
        SubjectType.UNASSIGNED_DEPOSIT, recorded.id().toString(), RETRY_REASON, Instant.EPOCH));
  }

  @Test
  void shouldRetryARefusedFeePostingBeforeReturningAgain() throws Exception {
    // given
    var failed = feePostingRefused(FEE_RETRIED_ADDRESS, FEE_RETRIED_TRANSFER_ID, FEE_RETRIED_KEY);
    var refusedReturn = sendReturn(failed.id(), "business-fee-return-2");
    var retried = retryPosting(failed.id(), "business-retry-fee");
    publish(context.postingResults(), FEE_RETRIED_ADDRESS,
      posted(posting(FEE_RETRIED_ADDRESS, FEE_RETRIED_KEY + ":RETURN_FEE_POSTING_TRIGGERED:1:2")));
    awaitStatus(FEE_RETRIED_TRANSFER_ID, UnassignedDepositStatus.RETURN_FEE_POSTING_COMPLETED);

    // when
    var again = sendReturn(failed.id(), "business-fee-return-3");

    // then
    assertThat(new Refusal(refusedReturn.statusCode(), objectMapper.readValue(refusedReturn.body(),
      ApiError.class))).isEqualTo(new Refusal(409, apiError(HttpStatus.CONFLICT, ErrorCodes.DEPOSIT_NOT_RETURNABLE,
        "Unassigned deposit %s cannot be returned in status RETURN_FEE_POSTING_FAILED".formatted(failed.id()))));
    assertThat(retried.statusCode()).as(retried.body()).isEqualTo(200);
    assertThat(again.statusCode()).as(again.body()).isEqualTo(200);
    assertThat(transferRequests.await(record -> FEE_RETRIED_ADDRESS.equals(record.key()), 2, PATIENCE).getLast())
      .extracting(record -> objectMapper.readValue(record.value(), RequestTransferCommand.class)
        .idempotencyReference())
      .isEqualTo(FEE_RETRIED_KEY + ":RETURN_TRIGGERED:2");
  }

  @Test
  void shouldReverseADepositDroppedWhileItsFeePostingIsRefusedOnceTheFeeIsPosted() throws Exception {
    // given
    var failed = feePostingRefused(FEE_DROPPED_ADDRESS, FEE_DROPPED_TRANSFER_ID, FEE_DROPPED_KEY);
    publish(CustodyTopics.DEPOSIT_DROPPED_NOTIFICATIONS, FEE_DROPPED_ADDRESS, new DepositDroppedNotification(null,
      FEE_DROPPED_ADDRESS, FEE_DROPPED_TRANSFER_ID, DEPOSIT_HASH, AssetCode.BTC, new BigDecimal("0.01"),
      SOME_TIME));
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(listed(FEE_DROPPED_TRANSFER_ID).droppedAt()).isNotNull());

    // when
    var retried = retryPosting(failed.id(), "business-retry-dropped-fee");
    publish(context.postingResults(), FEE_DROPPED_ADDRESS,
      posted(posting(FEE_DROPPED_ADDRESS, FEE_DROPPED_KEY + ":RETURN_FEE_POSTING_TRIGGERED:1:2")));
    var mirror = posting(FEE_DROPPED_ADDRESS, FEE_DROPPED_KEY + ":DEPOSIT_DROPPED");
    publish(context.postingResults(), FEE_DROPPED_ADDRESS, posted(mirror));

    // then
    assertThat(retried.statusCode()).as(retried.body()).isEqualTo(200);
    assertThat(mirror).usingRecursiveComparison().withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
      .isEqualTo(new PostingRequestedEvent(null, FEE_DROPPED_ADDRESS, FEE_DROPPED_KEY + ":DEPOSIT_DROPPED",
        UnassignedDeposit.DEPOSIT_DROPPED, List.of(
          debit(Account.OWED_TO_UNKNOWN_SENDERS, Asset.BTC, "0.01"),
          credit(Account.CUSTODY, Asset.BTC, "0.01"))));
    assertThat(awaitStatus(FEE_DROPPED_TRANSFER_ID, UnassignedDepositStatus.DROP_POSTING_COMPLETED).id())
      .isEqualTo(failed.id());
  }

  private UnassignedDepositResponse feePostingRefused(String address, String transferId, String key)
    throws IOException, InterruptedException {
    custodyService.stubValidation(new AddressValidationResponse(AssetCode.BTC, RETURN_ADDRESS, true, null, null));
    complianceService.stubScreeningForAnyUnassignedDeposit(com.cryptoswap.compliance.api.model.Asset.BTC,
      RETURN_ADDRESS,
      Decision.PROCEED);
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.00005")));
    publish(CustodyTopics.DEPOSIT_NOTIFICATIONS, address, unassignedDepositNotification(address, transferId,
      DEPOSIT_HASH, 2, AssetCode.BTC, "0.01", SOME_TIME));
    publish(context.postingResults(), address, posted(posting(address, key + ":DEPOSIT_POSTING_TRIGGERED")));
    var recorded = awaitStatus(transferId, UnassignedDepositStatus.DEPOSIT_POSTING_COMPLETED);
    var first = sendReturn(recorded.id(), "business-fee-return-1-" + transferId.substring(transferId.length() - 8));
    assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
    var transfer = only(transferRequests.await(record -> address.equals(record.key()), 1, PATIENCE),
      RequestTransferCommand.class);
    publish(CustodyTopics.TRANSFER_RESULTS, address, transferSettled(transfer, TransferOutcome.FAILED, RETURN_HASH,
      new BigDecimal("0.00004"), AssetCode.BTC, "The custody vendor refused the send", SOME_TIME));
    var fee = posting(address, key + ":RETURN_FEE_POSTING_TRIGGERED:1");
    publish(context.postingResults(), address, refused(fee, RefusalReason.UNBALANCED));
    return awaitStatus(transferId, UnassignedDepositStatus.RETURN_FEE_POSTING_FAILED);
  }

  @Test
  void shouldRefuseARetryOfADepositWhosePostingIsRecorded() throws Exception {
    // given
    publish(CustodyTopics.DEPOSIT_NOTIFICATIONS, NOT_RETRIED_ADDRESS, unassignedDepositNotification(
      NOT_RETRIED_ADDRESS, NOT_RETRIED_TRANSFER_ID, DEPOSIT_HASH, 2, AssetCode.BTC, "0.01", SOME_TIME));
    publish(context.postingResults(), NOT_RETRIED_ADDRESS,
      posted(posting(NOT_RETRIED_ADDRESS, NOT_RETRIED_KEY + ":DEPOSIT_POSTING_TRIGGERED")));
    var recorded = awaitStatus(NOT_RETRIED_TRANSFER_ID, UnassignedDepositStatus.DEPOSIT_POSTING_COMPLETED);

    // when
    var response = retryPosting(recorded.id(), "business-retry-refused");

    // then
    assertThat(new Refusal(response.statusCode(), objectMapper.readValue(response.body(), ApiError.class)))
      .isEqualTo(new Refusal(409, apiError(HttpStatus.CONFLICT, ErrorCodes.POSTING_RETRY_NOT_OFFERED,
        "Unassigned deposit %s offers no Posting retry in status DEPOSIT_POSTING_COMPLETED"
          .formatted(recorded.id()))));
  }

  private static int bothRecorded(@Nullable Object actual, @Nullable Object expected) {
    return actual != null && expected != null ? 0 : 1;
  }

  private static CryptoAmountResponse btc(String value) {
    return new CryptoAmountResponse(value, com.cryptoswap.exchange.api.model.Asset.BTC);
  }

  private void publish(String topic, Object record) {
    publish(topic, DEPOSIT_ADDRESS, record);
  }

  private void publish(String topic, String key, Object record) {
    otherServices.send(topic, key, objectMapper.writeValueAsString(record));
  }

  private <T> T only(List<ConsumerRecord<String, String>> records, Class<T> type) {
    assertThat(records).hasSize(1);
    return objectMapper.readValue(records.getFirst().value(), type);
  }

  private UnassignedDepositResponse awaitStatus(UnassignedDepositStatus status) {
    return awaitStatus(TRANSFER_ID, status);
  }

  private UnassignedDepositResponse awaitStatus(String transferId, UnassignedDepositStatus status) {
    return await().atMost(PATIENCE).until(() -> listed(transferId),
      deposit -> deposit != null && deposit.status() == status);
  }

  private UnassignedDepositResponse listed(String transferId) throws IOException, InterruptedException {
    var response = http
      .send(HttpRequest.newBuilder(URI.create(serviceUrl + OpsRoutes.UNASSIGNED_DEPOSITS + "?size=100"))
        .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
        .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
        .GET()
        .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), Page.class).content().stream()
      .filter(deposit -> transferId.equals(deposit.transferId()))
      .findFirst()
      .orElse(null);
  }

  private PostingRequestedEvent posting(String depositAddress, String reference) {
    return only(postingRequests.await(record -> depositAddress.equals(record.key()) && reference.equals(
      objectMapper.readValue(record.value(), PostingRequestedEvent.class).reference()), 1, PATIENCE),
      PostingRequestedEvent.class);
  }

  private HttpResponse<String> retryPosting(UUID id, String key) throws IOException, InterruptedException {
    var path = OpsRoutes.RETRY_UNASSIGNED_POSTING.replace("{unassignedDepositId}", id.toString());
    return http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key)
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new RetryUnassignedPostingRequest(RETRY_REASON))))
      .build(), HttpResponse.BodyHandlers.ofString());
  }

  private List<OperatorActionResponse> actionsOn(UUID id) throws IOException, InterruptedException {
    var uri = URI.create(serviceUrl + OpsRoutes.OPERATOR_ACTIONS + "?subjectType="
      + SubjectType.UNASSIGNED_DEPOSIT.name() + "&subject=" + id);
    var response = http.send(HttpRequest.newBuilder(uri)
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .GET().build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), ActionPage.class).content();
  }

  private UnassignedDepositResponse requestReturn(UUID id) throws IOException, InterruptedException {
    var response = sendReturn(id, "business-return-1");
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), UnassignedDepositResponse.class);
  }

  private HttpResponse<String> sendReturn(UUID id, String key) throws IOException, InterruptedException {
    var path = OpsRoutes.RETURN_UNASSIGNED_DEPOSIT.replace("{unassignedDepositId}", id.toString());
    return http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key)
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(
        new ReturnUnassignedDepositRequest(RETURN_ADDRESS, REASON))))
      .build(), HttpResponse.BodyHandlers.ofString());
  }
}
