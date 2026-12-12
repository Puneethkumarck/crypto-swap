package com.cryptoswap.exchange;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.completed;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST;
import static com.cryptoswap.exchange.common.ExtraDepositBusinessTestHelper.depositOf;
import static com.cryptoswap.exchange.common.ExtraDepositBusinessTestHelper.referenceOf;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueClientIp;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.ComplianceRecordResponse;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.compliance.api.model.DepositScreeningRequest;
import com.cryptoswap.compliance.api.model.ReviewDecisionRequest;
import com.cryptoswap.compliance.api.model.ReviewOutcome;
import com.cryptoswap.compliance.api.model.ScreeningResult;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.exchange.api.model.ApiError;
import com.cryptoswap.exchange.api.model.CooldownDepositReportRequest;
import com.cryptoswap.exchange.api.model.CooldownDepositRescreenRequest;
import com.cryptoswap.exchange.api.model.CooldownDepositReviewRequest;
import com.cryptoswap.exchange.api.model.CooldownReviewOutcome;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExtraDepositReturnRequest;
import com.cryptoswap.exchange.api.model.ExtraDepositStatus;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsExtraDepositResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.VerifyingReason;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.ExtraDepositBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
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
import java.time.temporal.ChronoUnit;
import java.util.List;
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
class CooldownDepositReviewBusinessTest extends BusinessTest {

  private static final Duration PATIENCE = Duration.ofSeconds(60);
  private static final Duration LATE_DEPOSIT_WINDOW = Duration.ofSeconds(3);
  private static final String REASON = "Checked by compliance";

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;
  private final HttpClient http = HttpClient.newHttpClient();

  private KafkaTestProducer otherServices;
  private ExchangeBusinessTestHelper helper;
  private ExtraDepositBusinessTestHelper extra;

  @Autowired
  CooldownDepositReviewBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper,
    WorkflowClient workflowClient, Environment environment, EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
  }

  @BeforeEach
  void openTopics() {
    otherServices = new KafkaTestProducer(context.kafkaBrokers());
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context,
      otherServices);
    extra = new ExtraDepositBusinessTestHelper(context, objectMapper, helper);
  }

  @AfterEach
  void closeTopics() {
    extra.close();
    otherServices.close();
  }

  @Test
  void shouldShowAHeldDepositUnderReviewAndRefundItToTheRefundAddressOnceAnOperatorDecides() throws Exception {
    // given
    var created = expired();
    var transferId = "transfer-held-" + UUID.randomUUID();
    var screening = held(created, transferId, Decision.HOLD);
    complianceService.stubComplianceRecord(created.exchangeId(), recordOf(created, screening, ScreeningResult.FLAGGED));
    complianceService.review().recordsReview(created.exchangeId(), "held-refund",
      new ReviewDecisionRequest(ReviewOutcome.REFUND, ALICE, screening.reference()));

    // when
    var decided = post(OpsRoutes.COOLDOWN_DEPOSIT_REVIEW_DECISION, created, transferId, "held-refund",
      new CooldownDepositReviewRequest(CooldownReviewOutcome.REFUND, REASON));
    extra.publishExtraDepositRefundCleared(created, transferId);
    var request = extra.transferRequest(created, referenceOf(created, transferId, "RETURN:1"));
    helper.publishTransferResult(completed(request, "0xrefund", new BigDecimal("0.00005"), AssetCode.BTC));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "RETURNED:1")));

    // then
    assertThat(decided.statusCode()).as(decided.body()).isEqualTo(200);
    assertThat(request.destinationAddress()).isEqualTo(SOME_REFUND_ADDRESS);
    assertThat(request.amount()).isEqualByComparingTo("0.0099");
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()),
      read -> read.status() == ExchangeStatus.EXPIRED && read.verifyingReason() == null);
  }

  @Test
  void shouldKeepAHeldDepositBlockedAndRecordWhenItsReportWasMade() throws Exception {
    // given
    var created = expired();
    var transferId = "transfer-kept-" + UUID.randomUUID();
    var screening = held(created, transferId, Decision.REFUSE);
    complianceService.review().recordsReview(created.exchangeId(), "held-keep",
      new ReviewDecisionRequest(ReviewOutcome.KEEP, ALICE, screening.reference()));
    var madeAt = Instant.now().minus(Duration.ofMinutes(5)).truncatedTo(ChronoUnit.MICROS);

    // when
    var kept = post(OpsRoutes.COOLDOWN_DEPOSIT_REVIEW_DECISION, created, transferId, "held-keep",
      new CooldownDepositReviewRequest(CooldownReviewOutcome.KEEP, REASON));
    var returned = post(OpsRoutes.RETURN_EXTRA_DEPOSIT.replace("{depositId}", recordOf(created).extraDepositId()
      .toString()), created, transferId, "held-return", new ExtraDepositReturnRequest(SOME_REFUND_ADDRESS, REASON));
    var reported = post(OpsRoutes.COOLDOWN_DEPOSIT_REPORT, created, transferId, "held-report",
      new CooldownDepositReportRequest(madeAt, "Report filed"));

    // then
    assertThat(kept.statusCode()).as(kept.body()).isEqualTo(200);
    assertThat(returned.statusCode()).isEqualTo(409);
    assertThat(objectMapper.readValue(returned.body(), ApiError.class).code()).isEqualTo("CSW-EXC-0040");
    assertThat(reported.statusCode()).as(reported.body()).isEqualTo(200);
    var record = recordOf(created);
    assertThat(record.status()).isEqualTo(ExtraDepositStatus.KEPT);
    assertThat(record.reportDue()).isFalse();
    assertThat(record.reportMadeAt()).isEqualTo(madeAt);
    var read = exchangeServiceClient.exchange(created.exchangeId());
    assertThat(read.status()).isEqualTo(ExchangeStatus.VERIFYING);
    assertThat(read.verifyingReason()).isEqualTo(VerifyingReason.DEPOSIT_REVIEW);
  }

  @Test
  void shouldScreenAgainAHoldTheVendorCouldNotAnswerThenRefundIt() throws Exception {
    // given
    var created = expired();
    var transferId = "transfer-rescreen-" + UUID.randomUUID();
    var screening = held(created, transferId, Decision.HOLD);
    complianceService.stubComplianceRecord(created.exchangeId(),
      recordOf(created, screening, ScreeningResult.UNAVAILABLE));

    // when
    var rescreened = post(OpsRoutes.RESCREEN_COOLDOWN_DEPOSIT, created, transferId, "held-rescreen",
      new CooldownDepositRescreenRequest(REASON));
    var again = extra.screeningRequest(created, referenceOf(created, transferId, "SCREENING:2"));
    helper.publishDecision(created, again.reference(), Decision.PROCEED);
    extra.publishExtraDepositRefundCleared(created, transferId);
    var request = extra.transferRequest(created, referenceOf(created, transferId, "RETURN:1"));
    helper.publishTransferResult(completed(request, "0xrefund", new BigDecimal("0.00005"), AssetCode.BTC));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "RETURNED:1")));

    // then
    assertThat(rescreened.statusCode()).as(rescreened.body()).isEqualTo(200);
    assertThat(complianceService.review().reviewCalls(created.exchangeId())).isZero();
    assertThat(request.destinationAddress()).isEqualTo(SOME_REFUND_ADDRESS);
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()).status(),
      status -> status == ExchangeStatus.EXPIRED);
  }

  @Test
  void shouldRefuseADecisionOnADepositStillBeingScreened() throws Exception {
    // given
    var created = expired();
    var transferId = "transfer-screening-" + UUID.randomUUID();
    helper.publishDeposit(depositOf(created, transferId, AssetCode.BTC, "0.01", 30));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "DEPOSIT:1")));
    extra.screeningRequest(created, referenceOf(created, transferId, "SCREENING:1"));

    // when
    var refused = post(OpsRoutes.COOLDOWN_DEPOSIT_REVIEW_DECISION, created, transferId, "screening-keep",
      new CooldownDepositReviewRequest(CooldownReviewOutcome.KEEP, REASON));

    // then
    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(objectMapper.readValue(refused.body(), ApiError.class).code()).isEqualTo("CSW-EXC-0043");
    assertThat(complianceService.review().reviewCalls(created.exchangeId())).isZero();
    assertThat(recordOf(created).status()).isEqualTo(ExtraDepositStatus.SCREENING_TRIGGERED);
  }

  private ExchangeResponse expired() {
    givenEveryCheckPasses();
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    var created = exchangeServiceClient.createExchange(UUID.randomUUID().toString(), uniqueClientIp(),
      CREATE_EXCHANGE_REQUEST);
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()).status(),
      status -> status == ExchangeStatus.EXPIRED);
    var cooling = created.depositDeadline().plus(LATE_DEPOSIT_WINDOW).plusSeconds(1);
    await().atMost(PATIENCE).until(() -> Instant.now().isAfter(cooling));
    return created;
  }

  private DepositScreeningRequest held(ExchangeResponse created, String transferId, Decision decision) {
    helper.publishDeposit(depositOf(created, transferId, AssetCode.BTC, "0.01", 30));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "DEPOSIT:1")));
    var screening = extra.screeningRequest(created, referenceOf(created, transferId, "SCREENING:1"));
    helper.publishDecision(created, screening.reference(), decision);
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()),
      read -> read.status() == ExchangeStatus.VERIFYING && read.ownStatus() == ExchangeStatus.EXPIRED
        && read.verifyingReason() == VerifyingReason.DEPOSIT_REVIEW);
    return screening;
  }

  private static ComplianceRecordResponse recordOf(ExchangeResponse created, DepositScreeningRequest screening,
    ScreeningResult result) {
    return new ComplianceRecordResponse(created.exchangeId(), List.of(),
      List.of(new ComplianceRecordResponse.DepositScreening(screening.reference(), screening.asset(),
        screening.depositAddress(), screening.transactionHash(), screening.amount(), result, Decision.HOLD,
        Instant.now())),
      List.of(), List.of());
  }

  private HttpResponse<String> post(String route, ExchangeResponse created, String transferId, String key,
    Object body) throws IOException, InterruptedException {
    var path = route.replace("{exchangeId}", created.exchangeId().toString()).replace("{transferId}", transferId);
    return http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, key)
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(body)))
      .build(), HttpResponse.BodyHandlers.ofString());
  }

  private OpsExtraDepositResponse recordOf(ExchangeResponse created) throws IOException, InterruptedException {
    var path = OpsRoutes.EXCHANGE.replace("{exchangeId}", created.exchangeId().toString());
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .GET().build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), OpsExchangeResponse.class).extraDeposits().getFirst();
  }
}
