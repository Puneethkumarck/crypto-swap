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
import static com.cryptoswap.exchange.test.fixtures.OpsExchangeFixtures.transactionHashOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.ComplianceRecordFixtures;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStage;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.OpsComplianceRecordResponse;
import com.cryptoswap.exchange.api.model.OpsDepositResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeSummaryResponse;
import com.cryptoswap.exchange.api.model.OpsPostingResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.api.model.Side;
import com.cryptoswap.exchange.api.model.StageHistoryResponse;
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
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

// An operator finds the Exchange a Guest is asking about and sees where its coins are, over the Ops Console routes
// with the test profile's keys (#36). The Guest creates the Exchange through exchange-service-client and its deposit
// is played as custody-service publishes it; ledger-service and compliance-service answer from stubs.
// exchange-service-client has no ops methods, so the ops routes are called with the JDK's HTTP client.
class OpsExchangeBusinessTest extends BusinessTest {

  // A Deposit Address no other Exchange of this class is given.
  private static final String UNIQUE_DEPOSIT_ADDRESS = "bc1qopsconsolesearch0000000000000000000000";

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;
  private final HttpClient http = HttpClient.newHttpClient();

  private KafkaTestProducer custody;
  private ExchangeBusinessTestHelper helper;

  // What a page says of itself, apart from its entries.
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
      List.of(summaryOf(created, ExchangeStatus.WAITING, ExchangeStage.AWAITING_DEPOSIT, null)),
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
      List.of(summaryOf(created, ExchangeStatus.CONFIRMING, ExchangeStage.DEPOSIT_CONFIRMING, hash)),
      new PageMetadata(20, 0, 1, 1)));
  }

  // A confirmed deposit is asked to be posted at once (ADR-0024); no Posting result is played, so the Exchange
  // stays in DEPOSIT_POSTING_TRIGGERED.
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
        List.of(history(ExchangeStage.AWAITING_DEPOSIT), history(ExchangeStage.DEPOSIT_CONFIRMING),
          history(ExchangeStage.DEPOSIT_CONFIRMED), history(ExchangeStage.DEPOSIT_POSTING_TRIGGERED))));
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

  // The Exchange as the search lists it; when it was created is the service's own clock.
  private static OpsExchangeSummaryResponse summaryOf(ExchangeResponse created, ExchangeStatus status,
    ExchangeStage stage, @Nullable String transactionHash) {
    return new OpsExchangeSummaryResponse(created.exchangeId(), status, stage, created.sendAmount(),
      created.receiveAmount(), created.depositAddress(), SOME_RECIPIENT_ADDRESS, SOME_REFUND_ADDRESS,
      transactionHash, Instant.EPOCH);
  }

  // A Stage the service moved to by itself; when is the service's own clock.
  private static StageHistoryResponse history(ExchangeStage stage) {
    return new StageHistoryResponse(stage, Instant.EPOCH, "system", null);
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
