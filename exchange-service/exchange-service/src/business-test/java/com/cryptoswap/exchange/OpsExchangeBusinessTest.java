package com.cryptoswap.exchange;

import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_RECIPIENT_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.PATIENCE;
import static com.cryptoswap.exchange.test.fixtures.DepositFixtures.SOME_TRANSFER_ID;
import static com.cryptoswap.exchange.test.fixtures.DepositNotificationFixtures.depositNotification;
import static com.cryptoswap.exchange.test.fixtures.LedgerServiceFixtures.somePostingPage;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.SOME_POSTING_PAGE;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.fullComplianceRecordResponse;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.postingResponseOf;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.summaryResponseOf;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.systemStageHistory;
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.transactionHashOf;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.SOME_FUNDING_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.SweepFixtures.sweepReference;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.ComplianceRecordFixtures;
import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.exchange.api.model.Asset;
import com.cryptoswap.exchange.api.model.CryptoAmountResponse;
import com.cryptoswap.exchange.api.model.ExchangeStage;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.OpsComplianceRecordResponse;
import com.cryptoswap.exchange.api.model.OpsDepositResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeSummaryResponse;
import com.cryptoswap.exchange.api.model.OpsPostingResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.OpsTransferKind;
import com.cryptoswap.exchange.api.model.OpsTransferResponse;
import com.cryptoswap.exchange.api.model.OpsTransferState;
import com.cryptoswap.exchange.api.model.Side;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.stubs.ledger.PostingsQuery;
import io.temporal.client.WorkflowClient;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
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

class OpsExchangeBusinessTest extends BusinessTest {

  private static final String UNIQUE_DEPOSIT_ADDRESS = "bc1qopsconsolesearch0000000000000000000000";

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;
  private final HttpClient http = HttpClient.newHttpClient();

  private KafkaTestProducer custody;
  private ExchangeBusinessTestHelper helper;

  private record PageMetadata(long size, long number, long totalElements, long totalPages) {
  }

  private record SummaryPage(List<OpsExchangeSummaryResponse> content, PageMetadata page) {
  }

  private record PostingsPage(List<OpsPostingResponse> content, PageMetadata page) {
  }

  @Autowired
  OpsExchangeBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper, WorkflowClient workflowClient,
    Environment environment, EventRouting routing) {
    super(port, objectMapper);
    this.objectMapper = objectMapper;
    this.workflowClient = workflowClient;
    this.context = TestContext.of(environment, routing);
  }

  @BeforeEach
  void openTopics() {
    custody = new KafkaTestProducer(context.kafkaBrokers());
    helper = new ExchangeBusinessTestHelper(exchangeServiceClient, objectMapper, workflowClient, context, custody);
  }

  @AfterEach
  void closeTopics() {
    custody.close();
  }

  @Test
  void shouldFindAWaitingExchangeByItsDepositAddress() throws Exception {
    // given
    givenEveryCheckPasses();
    custodyService.stubAssignmentForAnyExchange(AssetCode.BTC, UNIQUE_DEPOSIT_ADDRESS);
    var before = Instant.now();
    var created = helper.createdWithRunningWorkflow();

    // when
    var actual = read("%s?address=%s".formatted(OpsRoutes.EXCHANGES, UNIQUE_DEPOSIT_ADDRESS), SummaryPage.class);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("content.createdAt").isEqualTo(new SummaryPage(
      List.of(summaryResponseOf(created, ExchangeStatus.WAITING, ExchangeStage.AWAITING_DEPOSIT,
        SOME_RECIPIENT_ADDRESS, SOME_REFUND_ADDRESS, null)),
      new PageMetadata(20, 0, 1, 1)));
    assertThat(actual.content().getFirst().createdAt()).isBetween(before, Instant.now());
  }

  @Test
  void shouldFindAnExchangeByItsDepositsTransactionHash() throws Exception {
    // given
    givenEveryCheckPasses();
    var created = helper.createdWithRunningWorkflow();
    var hash = transactionHashOf(created.exchangeId());
    helper.publishDeposit(depositNotification(created.exchangeId(), SOME_TRANSFER_ID, hash, 0));
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(exchangeServiceClient.exchange(created.exchangeId())
      .status()).isEqualTo(ExchangeStatus.CONFIRMING));

    // when
    var actual = read("%s?transactionHash=%s".formatted(OpsRoutes.EXCHANGES, hash), SummaryPage.class);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("content.createdAt").isEqualTo(new SummaryPage(
      List.of(summaryResponseOf(created, ExchangeStatus.CONFIRMING, ExchangeStage.DEPOSIT_CONFIRMING,
        SOME_RECIPIENT_ADDRESS, SOME_REFUND_ADDRESS, hash)),
      new PageMetadata(20, 0, 1, 1)));
  }

  @Test
  void shouldShowAnExchangesStageHistoryAndDeposit() throws Exception {
    // given
    givenEveryCheckPasses();
    var created = helper.createdWithRunningWorkflow();
    var hash = transactionHashOf(created.exchangeId());
    helper.publishDeposit(depositNotification(created.exchangeId(), SOME_TRANSFER_ID, hash, 2));
    var path = OpsRoutes.EXCHANGE.replace("{exchangeId}", created.exchangeId().toString());
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(read(path, OpsExchangeResponse.class).stage())
      .isEqualTo(ExchangeStage.DEPOSIT_POSTING_TRIGGERED));

    // when
    var actual = read(path, OpsExchangeResponse.class);

    // then
    assertThat(actual).usingRecursiveComparison().ignoringFields("createdAt", "stageHistory.changedAt")
      .isEqualTo(new OpsExchangeResponse(created.exchangeId(), ExchangeStatus.CONFIRMING,
        ExchangeStage.DEPOSIT_POSTING_TRIGGERED, Side.SEND, created.sendAmount(), created.receiveAmount(),
        created.depositAddress(), SOME_RECIPIENT_ADDRESS, SOME_REFUND_ADDRESS, created.depositDeadline(),
        Instant.EPOCH, false, new OpsDepositResponse(SOME_TRANSFER_ID, hash, created.sendAmount(), 2, 2),
        List.of(), List.of(), List.of(systemStageHistory(ExchangeStage.AWAITING_DEPOSIT),
          systemStageHistory(ExchangeStage.DEPOSIT_CONFIRMING),
          systemStageHistory(ExchangeStage.DEPOSIT_CONFIRMED),
          systemStageHistory(ExchangeStage.DEPOSIT_POSTING_TRIGGERED))));
  }

  @Test
  void shouldShowAnExchangesPostingsFromLedgerService() throws Exception {
    // given
    givenEveryCheckPasses();
    var created = helper.createdWithRunningWorkflow();
    ledgerService.stubPostings(new PostingsQuery(created.exchangeId(), 0, 20), somePostingPage(created.exchangeId()));

    // when
    var actual = read(OpsRoutes.EXCHANGE_POSTINGS.replace("{exchangeId}", created.exchangeId().toString()),
      PostingsPage.class);

    // then
    assertThat(actual).isEqualTo(new PostingsPage(SOME_POSTING_PAGE.items().stream()
      .map(posting -> postingResponseOf(posting)).toList(), new PageMetadata(20, 0, 2, 1)));
  }

  @Test
  void shouldShowAnExchangesComplianceRecordFromComplianceService() throws Exception {
    // given
    givenEveryCheckPasses();
    var created = helper.createdWithRunningWorkflow();
    complianceService.stubComplianceRecord(created.exchangeId(),
      ComplianceRecordFixtures.fullComplianceRecord(created.exchangeId()));

    // when
    var actual = read(OpsRoutes.EXCHANGE_COMPLIANCE_RECORD.replace("{exchangeId}", created.exchangeId().toString()),
      OpsComplianceRecordResponse.class);

    // then
    assertThat(actual).isEqualTo(fullComplianceRecordResponse(created.exchangeId()));
  }

  @Test
  void shouldFindASweptExchangeByItsSweepsHashAndShowTheSweep() throws Exception {
    // given
    givenEveryCheckPasses();
    givenTheVenueGivesItsFundingAddress();
    var created = helper.createdWithRunningWorkflow();
    var path = OpsRoutes.EXCHANGE.replace("{exchangeId}", created.exchangeId().toString());
    var sweepHash = sweepHashOf(created.exchangeId());
    helper.publishDeposit(created, 2);
    awaitStage(path, ExchangeStage.DEPOSIT_POSTING_TRIGGERED);
    helper.publishPosted(created);
    awaitStage(path, ExchangeStage.DEPOSIT_SCREENING_TRIGGERED);
    helper.publishDecision(created, Decision.PROCEED);
    awaitStage(path, ExchangeStage.SWEEP_TRIGGERED);
    helper.publishSweepCompleted(created, sweepHash);
    awaitStage(path, ExchangeStage.VENUE_CREDIT_TRIGGERED);

    // when
    var actual = read("%s?transactionHash=%s".formatted(OpsRoutes.EXCHANGES, sweepHash), SummaryPage.class);

    // then
    assertThat(actual.content()).extracting(OpsExchangeSummaryResponse::exchangeId)
      .containsExactly(created.exchangeId());
    assertThat(read(path, OpsExchangeResponse.class).transfers()).containsExactly(new OpsTransferResponse(
      OpsTransferKind.SWEEP, sweepReference(created.exchangeId()), new CryptoAmountResponse("0.5", Asset.BTC), null,
      SOME_FUNDING_ADDRESS,
      OpsTransferState.COMPLETED, sweepHash, new CryptoAmountResponse("0.0001", Asset.BTC), null, null, null));
  }

  private void awaitStage(String path, ExchangeStage stage) {
    await().atMost(PATIENCE).untilAsserted(() -> assertThat(read(path, OpsExchangeResponse.class).stage())
      .isEqualTo(stage));
  }

  private static String sweepHashOf(UUID exchangeId) {
    return new StringBuilder(transactionHashOf(exchangeId)).reverse().toString();
  }

  private <T> T read(String pathAndQuery, Class<T> type) throws IOException, InterruptedException {
    var response = http.send(HttpRequest.newBuilder(URI.create(serviceUrl + pathAndQuery))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .GET()
      .build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), type);
  }
}
