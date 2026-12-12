package com.cryptoswap.exchange;

import static com.cryptoswap.custody.api.model.CustodyApiFixtures.completed;
import static com.cryptoswap.custody.api.model.CustodyApiFixtures.releaseDepositAddressCommand;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.CREATE_EXCHANGE_REQUEST_WITHOUT_REFUND_ADDRESS;
import static com.cryptoswap.exchange.api.model.GuestExchangeFixtures.REFUND_ADDRESS_REQUEST;
import static com.cryptoswap.exchange.common.ExchangeBusinessTestHelper.keyedBy;
import static com.cryptoswap.exchange.common.ExtraDepositBusinessTestHelper.depositOf;
import static com.cryptoswap.exchange.common.ExtraDepositBusinessTestHelper.referenceOf;
import static com.cryptoswap.exchange.test.fixtures.CreationLimitFixtures.uniqueClientIp;
import static com.cryptoswap.exchange.test.fixtures.ExchangeFixtures.SOME_REFUND_ADDRESS;
import static com.cryptoswap.exchange.test.fixtures.HoldingFixtures.SOME_HELD_ADDRESS_REASON;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.ALICE_KEY;
import static com.cryptoswap.exchange.test.fixtures.OperatorFixtures.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.cryptoswap.compliance.api.model.Decision;
import com.cryptoswap.custody.api.model.AssetCode;
import com.cryptoswap.custody.api.model.CustodyTopics;
import com.cryptoswap.custody.api.model.NetworkFeeResponse;
import com.cryptoswap.custody.api.model.ReleaseDepositAddressCommand;
import com.cryptoswap.custody.api.model.TransferPurpose;
import com.cryptoswap.exchange.api.model.ExchangeResponse;
import com.cryptoswap.exchange.api.model.ExchangeStatus;
import com.cryptoswap.exchange.api.model.ExtraDepositStatus;
import com.cryptoswap.exchange.api.model.HeldRefundAddressDecisionRequest;
import com.cryptoswap.exchange.api.model.HeldRefundAddressOutcome;
import com.cryptoswap.exchange.api.model.LaterDepositRefundState;
import com.cryptoswap.exchange.api.model.LaterDepositResponse;
import com.cryptoswap.exchange.api.model.OpsExchangeResponse;
import com.cryptoswap.exchange.api.model.OpsExtraDepositResponse;
import com.cryptoswap.exchange.api.model.OpsRoutes;
import com.cryptoswap.exchange.application.config.EventRouting;
import com.cryptoswap.exchange.common.ExchangeBusinessTestHelper;
import com.cryptoswap.exchange.common.ExtraDepositBusinessTestHelper;
import com.cryptoswap.exchange.common.TestContext;
import com.cryptoswap.exchange.test.KafkaTestProducer;
import com.cryptoswap.exchange.test.KafkaTestTopic;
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
import java.util.Objects;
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
  "application.exchange.deposit-address-cooldown=PT15S",
  "application.exchange.holding-move-delay=PT20S"})
class CooldownDepositRefundPendingBusinessTest extends BusinessTest {

  private static final Duration PATIENCE = Duration.ofSeconds(90);
  private static final Duration LATE_DEPOSIT_WINDOW = Duration.ofSeconds(3);

  private final ObjectMapper objectMapper;
  private final WorkflowClient workflowClient;
  private final TestContext context;

  private KafkaTestProducer otherServices;
  private ExchangeBusinessTestHelper helper;
  private ExtraDepositBusinessTestHelper extra;
  private KafkaTestTopic releaseTopic;

  @Autowired
  CooldownDepositRefundPendingBusinessTest(@LocalServerPort int port, ObjectMapper objectMapper,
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
    releaseTopic = new KafkaTestTopic(context.kafkaBrokers(), CustodyTopics.DEPOSIT_ADDRESS_RELEASES);
  }

  @AfterEach
  void closeTopics() {
    extra.close();
    releaseTopic.close();
    otherServices.close();
  }

  @Test
  void shouldShowRefundPendingAndRefundTheLaterDepositToTheAddressTheGuestGives() {
    // given
    var created = expiredWithoutRefundAddress();
    var transferId = "transfer-pending-" + UUID.randomUUID();
    waitingForAnAddress(created, transferId);

    // when
    exchangeServiceClient.giveRefundAddress(created.exchangeId(), UUID.randomUUID().toString(),
      REFUND_ADDRESS_REQUEST);
    extra.publishExtraDepositRefundCleared(created, transferId);
    var refund = extra.transferRequest(created, referenceOf(created, transferId, "RETURN:1"));
    helper.publishTransferResult(completed(refund, "0xrefund", new BigDecimal("0.00005"), AssetCode.BTC));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "RETURNED:1")));

    // then
    assertThat(refund.purpose()).isEqualTo(TransferPurpose.RETURN_DEPOSIT);
    assertThat(refund.destinationAddress()).isEqualTo(SOME_REFUND_ADDRESS);
    assertThat(refund.amount()).isEqualByComparingTo("0.0099");
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()),
      read -> read.status() == ExchangeStatus.EXPIRED && stateOf(read) == LaterDepositRefundState.REFUNDED);
  }

  @Test
  void shouldMoveTheLaterDepositToTheHoldingWalletAndRefundItOnceAnOperatorReleasesTheAddress() throws Exception {
    // given
    var created = expiredWithoutRefundAddress();
    var transferId = "transfer-moved-" + UUID.randomUUID();
    waitingForAnAddress(created, transferId);
    var move = extra.transferRequest(created, referenceOf(created, transferId, "HOLD:1"));
    helper.publishTransferResult(completed(move, "0xmove", new BigDecimal("0.00005"), AssetCode.BTC));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "HELD:1")));
    await().atMost(PATIENCE).until(() -> recordOf(created).status(),
      status -> status == ExtraDepositStatus.HOLDING_POSTING_COMPLETED);
    var releases = releaseTopic.await(keyedBy(created), 1, PATIENCE);
    exchangeServiceClient.giveRefundAddress(created.exchangeId(), UUID.randomUUID().toString(),
      REFUND_ADDRESS_REQUEST);
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()),
      read -> stateOf(read) == LaterDepositRefundState.ADDRESS_HELD);

    // when
    var released = release(created);
    extra.publishExtraDepositRefundCleared(created, transferId);
    var claim = extra.transferRequest(created, referenceOf(created, transferId, "CLAIM:1"));
    helper.publishTransferResult(completed(claim, "0xclaim", new BigDecimal("0.00005"), AssetCode.BTC));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "CLAIMED:1")));

    // then
    assertThat(List.of(move.purpose(), claim.purpose()))
      .containsExactly(TransferPurpose.MOVE_TO_HOLDING, TransferPurpose.REFUND_FROM_HOLDING);
    assertThat(move.amount()).isEqualByComparingTo("0.0099");
    assertThat(released.statusCode()).as(released.body()).isEqualTo(200);
    assertThat(releases)
      .extracting(release -> objectMapper.readValue(release.value(), ReleaseDepositAddressCommand.class))
      .containsExactly(releaseDepositAddressCommand(created.exchangeId()));
    assertThat(releaseTopic.readToEnd(keyedBy(created))).hasSize(1);
    assertThat(claim.destinationAddress()).isEqualTo(SOME_REFUND_ADDRESS);
    assertThat(claim.amount()).isEqualByComparingTo("0.0098");
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()),
      read -> read.status() == ExchangeStatus.EXPIRED && stateOf(read) == LaterDepositRefundState.REFUNDED);
  }

  private ExchangeResponse expiredWithoutRefundAddress() {
    givenEveryCheckPasses();
    custodyService.stubNetworkFee(new NetworkFeeResponse(AssetCode.BTC, AssetCode.BTC, new BigDecimal("0.0001")));
    var created = exchangeServiceClient.createExchange(UUID.randomUUID().toString(), uniqueClientIp(),
      CREATE_EXCHANGE_REQUEST_WITHOUT_REFUND_ADDRESS);
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()).status(),
      status -> status == ExchangeStatus.EXPIRED);
    var cooling = created.depositDeadline().plus(LATE_DEPOSIT_WINDOW).plusSeconds(1);
    await().atMost(PATIENCE).until(() -> Instant.now().isAfter(cooling));
    return created;
  }

  private void waitingForAnAddress(ExchangeResponse created, String transferId) {
    helper.publishDeposit(depositOf(created, transferId, AssetCode.BTC, "0.01", 30));
    helper.publishPosted(extra.posting(created, referenceOf(created, transferId, "DEPOSIT:1")));
    var screening = extra.screeningRequest(created, referenceOf(created, transferId, "SCREENING:1"));
    helper.publishDecision(created, screening.reference(), Decision.PROCEED);
    await().atMost(PATIENCE).until(() -> exchangeServiceClient.exchange(created.exchangeId()),
      read -> read.status() == ExchangeStatus.REFUND_PENDING && read.ownStatus() == ExchangeStatus.EXPIRED
        && stateOf(read) == LaterDepositRefundState.NO_REFUND_ADDRESS);
  }

  private static LaterDepositRefundState stateOf(ExchangeResponse read) {
    return Objects.requireNonNullElse(read.laterDeposits(), List.<LaterDepositResponse>of()).stream()
      .map(LaterDepositResponse::state).findFirst().orElse(null);
  }

  private OpsExtraDepositResponse recordOf(ExchangeResponse created) throws IOException, InterruptedException {
    var path = OpsRoutes.EXCHANGE.replace("{exchangeId}", created.exchangeId().toString());
    var response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .GET().build(), HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return objectMapper.readValue(response.body(), OpsExchangeResponse.class).extraDeposits().getFirst();
  }

  private HttpResponse<String> release(ExchangeResponse created) throws IOException, InterruptedException {
    var path = OpsRoutes.EXCHANGE_HELD_REFUND_ADDRESS.replace("{exchangeId}", created.exchangeId().toString());
    return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(serviceUrl + path))
      .header(HttpHeaders.AUTHORIZATION, bearer(ALICE_KEY))
      .header(OpsRoutes.IDEMPOTENCY_KEY_HEADER, UUID.randomUUID().toString())
      .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
      .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
      .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(new HeldRefundAddressDecisionRequest(
        HeldRefundAddressOutcome.RELEASE, SOME_REFUND_ADDRESS, SOME_HELD_ADDRESS_REASON))))
      .build(), HttpResponse.BodyHandlers.ofString());
  }
}
